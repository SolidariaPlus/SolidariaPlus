package com.solidaria.savings.adapter.output.jdbc;

import com.solidaria.savings.application.port.output.EligibilityReplicaPort;
import com.solidaria.savings.domain.MemberEligibilitySnapshot;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Local replica of the eligibility of MS-01 (ADR-002). Versions only move forward (ADR-093). */
@Repository
public class JdbcEligibilityReplicaAdapter implements EligibilityReplicaPort {

    private final JdbcClient jdbc;

    public JdbcEligibilityReplicaAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public MemberEligibilitySnapshot readSnapshot(String memberId) {
        return jdbc.sql("SELECT member_id, can_transact, version FROM member_eligibility_replica WHERE member_id = :id")
                .param("id", UUID.fromString(memberId))
                .query((rs, row) -> new MemberEligibilitySnapshot(
                        rs.getString("member_id"), rs.getBoolean("can_transact"), rs.getInt("version")))
                .optional()
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Instant> lastHeartbeat(String memberId) {
        // The member's own event and the heartbeat of the whole stream both prove the replica is fresh
        return jdbc.sql("""
                        SELECT GREATEST(
                                   r.last_heartbeat_at,
                                   COALESCE((SELECT last_heartbeat_at FROM eligibility_heartbeat WHERE id = 1),
                                            r.last_heartbeat_at)) AS last_seen
                        FROM member_eligibility_replica r WHERE r.member_id = :id
                        """)
                .param("id", UUID.fromString(memberId))
                .query((rs, row) ->
                        rs.getObject("last_seen", OffsetDateTime.class).toInstant())
                .optional();
    }

    @Override
    @Transactional
    public boolean refreshHeartbeat(Instant watermark, Instant emittedAt) {
        // An older watermark never overwrites a newer one; the same watermark refreshes the time
        return jdbc.sql("""
                                INSERT INTO eligibility_heartbeat (id, watermark, last_heartbeat_at)
                                VALUES (1, :watermark, :emittedAt)
                                ON CONFLICT (id) DO UPDATE SET
                                    watermark = EXCLUDED.watermark,
                                    last_heartbeat_at = GREATEST(
                                        eligibility_heartbeat.last_heartbeat_at, EXCLUDED.last_heartbeat_at)
                                WHERE eligibility_heartbeat.watermark <= EXCLUDED.watermark
                                """)
                        .param("watermark", OffsetDateTime.ofInstant(watermark, ZoneOffset.UTC))
                        .param("emittedAt", OffsetDateTime.ofInstant(emittedAt, ZoneOffset.UTC))
                        .update()
                > 0;
    }

    @Override
    @Transactional
    public boolean upsert(MemberEligibilitySnapshot snapshot, Instant heartbeatAt) {
        // A heartbeat repeats the current version, so equal versions refresh the heartbeat; older ones are dropped.
        return jdbc.sql("""
                                INSERT INTO member_eligibility_replica
                                    (member_id, can_transact, version, last_heartbeat_at)
                                VALUES (:id, :canTransact, :version, :heartbeat)
                                ON CONFLICT (member_id) DO UPDATE SET
                                    can_transact = EXCLUDED.can_transact,
                                    version = EXCLUDED.version,
                                    last_heartbeat_at = GREATEST(
                                        member_eligibility_replica.last_heartbeat_at, EXCLUDED.last_heartbeat_at)
                                WHERE member_eligibility_replica.version <= EXCLUDED.version
                                """)
                        .param("id", UUID.fromString(snapshot.memberRef()))
                        .param("canTransact", snapshot.canTransact())
                        .param("version", snapshot.version())
                        .param("heartbeat", OffsetDateTime.ofInstant(heartbeatAt, ZoneOffset.UTC))
                        .update()
                > 0;
    }
}

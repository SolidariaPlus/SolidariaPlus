package com.solidariaplus.savings.interestandcontributions.adapter.output.jdbc;

import com.solidariaplus.savings.interestandcontributions.adapter.config.PersistenceAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.output.MemberReplicaPort;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@PersistenceAdapter
public class JdbcMemberReplicaAdapter implements MemberReplicaPort {

    private final JdbcClient jdbc;

    public JdbcMemberReplicaAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean exists(UUID memberId) {
        return jdbc.sql("SELECT 1 FROM member_replica WHERE member_id = :member")
                .param("member", memberId)
                .query(Integer.class)
                .optional()
                .isPresent();
    }

    @Override
    public void save(UUID memberId, boolean active, Instant occurredAt) {
        jdbc.sql("""
                        INSERT INTO member_replica (member_id, active, changed_at)
                        VALUES (:member, :active, :at)
                        ON CONFLICT (member_id) DO UPDATE SET
                            active = EXCLUDED.active, changed_at = EXCLUDED.changed_at
                        WHERE member_replica.changed_at <= EXCLUDED.changed_at
                        """)
                .param("member", memberId)
                .param("active", active)
                .param("at", SqlTypes.timestamp(occurredAt))
                .update();
    }

    @Override
    public List<UUID> activeMembers(UUID afterMemberId, int size) {
        return jdbc.sql("""
                        SELECT member_id FROM member_replica
                        WHERE active AND (CAST(:after AS uuid) IS NULL OR member_id > CAST(:after AS uuid))
                        ORDER BY member_id LIMIT :size
                        """)
                .param("after", afterMemberId == null ? null : afterMemberId.toString(), Types.VARCHAR)
                .param("size", size)
                .query(UUID.class)
                .list();
    }
}

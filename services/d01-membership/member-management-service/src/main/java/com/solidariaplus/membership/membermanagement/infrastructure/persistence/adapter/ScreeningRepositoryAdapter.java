package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.model.ScreeningHit;
import com.solidariaplus.membership.membermanagement.domain.model.ScreeningSubject;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import com.solidariaplus.membership.membermanagement.domain.port.output.ScreeningRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class ScreeningRepositoryAdapter implements ScreeningRepository {
    private final JdbcClient jdbc;

    public ScreeningRepositoryAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ScreeningSubject> subjectsAfter(UUID memberId, int limit) {
        return jdbc.sql("""
                        SELECT member_id, identity_number_enc, full_name_enc FROM members
                        WHERE status IN ('PENDING', 'ACTIVE', 'SUSPENDED')
                          AND (CAST(:after AS uuid) IS NULL OR member_id > CAST(:after AS uuid))
                        ORDER BY member_id LIMIT :limit
                        """)
                .param("after", memberId == null ? null : memberId.toString())
                .param("limit", limit)
                .query((row, index) -> subject(row))
                .list();
    }

    @Override
    public List<ScreeningSubject> admittedNotScreened(int limit) {
        return jdbc.sql("""
                        SELECT member_id, identity_number_enc, full_name_enc FROM members
                        WHERE status IN ('ACTIVE', 'SUSPENDED') AND screened_at IS NULL
                        ORDER BY member_id LIMIT :limit
                        """)
                .param("limit", limit)
                .query((row, index) -> subject(row))
                .list();
    }

    private static ScreeningSubject subject(ResultSet row) throws SQLException {
        return new ScreeningSubject(
                row.getObject("member_id", UUID.class),
                row.getString("identity_number_enc"),
                row.getString("full_name_enc"));
    }

    @Override
    public void markScreened(UUID memberId, Instant at) {
        jdbc.sql("UPDATE members SET screened_at = :at WHERE member_id = :id")
                .param("at", Timestamp.from(at))
                .param("id", memberId)
                .update();
    }

    @Override
    public boolean saveMatch(UUID memberId, UUID listId, UUID runId, ScreeningHit hit, Instant at) {
        return jdbc.sql("""
                        INSERT INTO screening_matches
                            (match_id, list_id, member_id, screening_run_id,
                             list_entry_ref, match_type, score, detected_at)
                        VALUES (:id, :listId, :memberId, :runId, :reference, :type, :score, :at)
                        ON CONFLICT (list_id, member_id, list_entry_ref) DO NOTHING
                        """)
                        .param("id", Uuids.v7())
                        .param("listId", listId)
                        .param("memberId", memberId)
                        .param("runId", runId)
                        .param("reference", hit.entryRef())
                        .param("type", hit.matchType().name())
                        .param("score", hit.score())
                        .param("at", Timestamp.from(at))
                        .update()
                == 1;
    }
}

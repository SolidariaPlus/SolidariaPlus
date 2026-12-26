package com.solidariaplus.savings.interestandcontributions.adapter.output.jdbc;

import com.solidariaplus.savings.interestandcontributions.adapter.config.PersistenceAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RevokedSessionPort;
import java.sql.Types;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;

@Repository
@PersistenceAdapter
public class JdbcRevokedSessionAdapter implements RevokedSessionPort {

    private static final String SUBJECT_PREFIX = "sub:";

    private final JdbcClient jdbc;

    public JdbcRevokedSessionAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean isRevoked(String sessionId, String subject, Instant issuedAt) {
        // A token issued after a revocation of the subject belongs to a new session
        return jdbc.sql("""
                        SELECT 1 FROM revoked_sessions
                        WHERE expires_at > NOW()
                          AND (session_id = :session
                               OR (session_id = :subject AND revoked_at >= :issuedAt))
                        LIMIT 1
                        """)
                .param("session", sessionId, Types.VARCHAR)
                .param("subject", subject == null ? null : SUBJECT_PREFIX + subject, Types.VARCHAR)
                .param("issuedAt", SqlTypes.timestamp(issuedAt), Types.TIMESTAMP_WITH_TIMEZONE)
                .query(Integer.class)
                .optional()
                .isPresent();
    }

    @Override
    public void save(String sessionId, Instant expiresAt) {
        upsert(sessionId, Instant.now(), expiresAt);
    }

    @Override
    public void saveSubject(String subject, Instant revokedAt, Instant expiresAt) {
        upsert(SUBJECT_PREFIX + subject, revokedAt, expiresAt);
    }

    @Scheduled(cron = "${solidaria.contributions.revoked-sessions.cleanup-cron:0 */10 * * * *}")
    void purgeExpired() {
        jdbc.sql("DELETE FROM revoked_sessions WHERE expires_at <= NOW()").update();
    }

    private void upsert(String id, Instant revokedAt, Instant expiresAt) {
        jdbc.sql("""
                        INSERT INTO revoked_sessions (session_id, revoked_at, expires_at)
                        VALUES (:id, :revokedAt, :expiresAt)
                        ON CONFLICT (session_id) DO UPDATE SET
                            revoked_at = GREATEST(revoked_sessions.revoked_at, EXCLUDED.revoked_at),
                            expires_at = GREATEST(revoked_sessions.expires_at, EXCLUDED.expires_at)
                        """)
                .param("id", id)
                .param("revokedAt", SqlTypes.timestamp(revokedAt))
                .param("expiresAt", SqlTypes.timestamp(expiresAt))
                .update();
    }
}

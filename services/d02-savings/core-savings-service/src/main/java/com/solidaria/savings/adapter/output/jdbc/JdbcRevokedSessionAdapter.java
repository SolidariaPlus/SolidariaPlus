package com.solidaria.savings.adapter.output.jdbc;

import com.solidaria.savings.application.port.output.RevokedSessionPort;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Revoked sessions (ADR-083). A row lives as long as the token it revokes. */
@Repository
public class JdbcRevokedSessionAdapter implements RevokedSessionPort {

    /** The revocation of every session of a subject lives in the same table, under this prefix. */
    private static final String SUBJECT_PREFIX = "sub:";

    private final JdbcClient jdbc;

    public JdbcRevokedSessionAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isRevoked(String sessionId) {
        return jdbc.sql("SELECT 1 FROM revoked_sessions WHERE session_id = :id AND expires_at > NOW()")
                .param("id", sessionId)
                .query(Integer.class)
                .optional()
                .isPresent();
    }

    @Override
    @Transactional
    public void save(String sessionId, Instant expiresAt) {
        jdbc.sql("""
                        INSERT INTO revoked_sessions (session_id, revoked_at, expires_at)
                        VALUES (:id, NOW(), :expiresAt)
                        ON CONFLICT (session_id) DO UPDATE SET
                            expires_at = GREATEST(revoked_sessions.expires_at, EXCLUDED.expires_at)
                        """)
                .param("id", sessionId)
                .param("expiresAt", OffsetDateTime.ofInstant(expiresAt, ZoneOffset.UTC))
                .update();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSubjectRevoked(String subject, Instant issuedAt) {
        // A token issued after the revocation belongs to a new session and stays valid
        return jdbc.sql("""
                        SELECT 1 FROM revoked_sessions
                        WHERE session_id = :id AND expires_at > NOW() AND revoked_at >= :issuedAt
                        """)
                .param("id", SUBJECT_PREFIX + subject)
                .param("issuedAt", OffsetDateTime.ofInstant(issuedAt, ZoneOffset.UTC))
                .query(Integer.class)
                .optional()
                .isPresent();
    }

    @Override
    @Transactional
    public void saveSubject(String subject, Instant revokedAt, Instant expiresAt) {
        jdbc.sql("""
                        INSERT INTO revoked_sessions (session_id, revoked_at, expires_at)
                        VALUES (:id, :revokedAt, :expiresAt)
                        ON CONFLICT (session_id) DO UPDATE SET
                            revoked_at = GREATEST(revoked_sessions.revoked_at, EXCLUDED.revoked_at),
                            expires_at = GREATEST(revoked_sessions.expires_at, EXCLUDED.expires_at)
                        """)
                .param("id", SUBJECT_PREFIX + subject)
                .param("revokedAt", OffsetDateTime.ofInstant(revokedAt, ZoneOffset.UTC))
                .param("expiresAt", OffsetDateTime.ofInstant(expiresAt, ZoneOffset.UTC))
                .update();
    }

    @Transactional
    public int purgeExpired(Instant now) {
        return jdbc.sql("DELETE FROM revoked_sessions WHERE expires_at <= :now")
                .param("now", OffsetDateTime.ofInstant(now, ZoneOffset.UTC))
                .update();
    }

    @Scheduled(cron = "${savings.revoked-sessions.cleanup-cron:0 */10 * * * *}")
    void scheduledPurge() {
        purgeExpired(Instant.now());
    }
}

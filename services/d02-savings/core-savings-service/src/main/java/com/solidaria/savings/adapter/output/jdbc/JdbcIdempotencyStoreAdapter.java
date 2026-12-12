package com.solidaria.savings.adapter.output.jdbc;

import com.solidaria.savings.application.IdempotencyRecord;
import com.solidaria.savings.application.port.output.IdempotencyStorePort;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Idempotency records with 7-day retention (ADR-023). The first record stored for a key wins. */
@Repository
public class JdbcIdempotencyStoreAdapter implements IdempotencyStorePort {

    private final JdbcClient jdbc;

    public JdbcIdempotencyStoreAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean exists(String key) {
        return get(key).isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<IdempotencyRecord> get(String key) {
        return jdbc.sql("""
                        SELECT idempotency_key, member_id, response_type, serialized_response, created_at, expires_at
                        FROM idempotency_records
                        WHERE idempotency_key = :key AND expires_at > NOW()
                        """)
                .param("key", key)
                .query((rs, row) -> new IdempotencyRecord(
                        rs.getString("idempotency_key"),
                        rs.getString("member_id"),
                        rs.getString("response_type"),
                        rs.getString("serialized_response"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("expires_at", OffsetDateTime.class).toInstant()))
                .optional();
    }

    @Override
    @Transactional
    public void save(String key, IdempotencyRecord record) {
        jdbc.sql("""
                        INSERT INTO idempotency_records (
                            idempotency_key, member_id, response_type, serialized_response, created_at, expires_at)
                        VALUES (:key, :memberId, :responseType, :response, :createdAt, :expiresAt)
                        ON CONFLICT (idempotency_key) DO NOTHING
                        """)
                .param("key", key)
                .param("memberId", record.memberId())
                .param("responseType", record.responseType())
                .param("response", record.serializedResponse())
                .param("createdAt", OffsetDateTime.ofInstant(record.createdAt(), ZoneOffset.UTC))
                .param("expiresAt", OffsetDateTime.ofInstant(record.expiresAt(), ZoneOffset.UTC))
                .update();
    }

    /** Removes the records past their retention. Served by {@code idx_idempotency_records_expires_at}. */
    @Transactional
    public int purgeExpired(Instant now) {
        return jdbc.sql("DELETE FROM idempotency_records WHERE expires_at <= :now")
                .param("now", OffsetDateTime.ofInstant(now, ZoneOffset.UTC))
                .update();
    }

    @Scheduled(cron = "${savings.idempotency.cleanup-cron:0 15 * * * *}")
    void scheduledPurge() {
        purgeExpired(Instant.now());
    }
}

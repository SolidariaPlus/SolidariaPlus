package com.solidaria.savings.adapter.output.jdbc;

import com.solidaria.savings.application.StatementEntry;
import com.solidaria.savings.application.port.output.StatementQueryPort;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Statement reads over the event stream. Both queries walk the index
 * {@code (account_id, occurred_at, sequence_number)} (p95 <= 300 ms, RNF-PERF-04).
 */
@Repository
public class JdbcStatementQueryAdapter implements StatementQueryPort {

    private static final String SIGNED_AMOUNT = """
            CASE event_type
                WHEN 'AccountOpened' THEN (payload_json ->> 'opening_balance_cents')::bigint
                WHEN 'AccountCredited' THEN (payload_json ->> 'amount_cents')::bigint
                WHEN 'InterestCredited' THEN (payload_json ->> 'interest_cents')::bigint
                WHEN 'AccountDebited' THEN -(payload_json ->> 'amount_cents')::bigint
                ELSE 0
            END""";

    private final JdbcClient jdbc;

    public JdbcStatementQueryAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public long balanceBefore(String accountId, Instant instant) {
        return jdbc.sql("SELECT COALESCE(SUM(" + SIGNED_AMOUNT + "), 0) FROM savings_account_events"
                        + " WHERE account_id = :accountId AND occurred_at < :before")
                .param("accountId", UUID.fromString(accountId))
                .param("before", utc(instant))
                .query(Long.class)
                .single();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StatementEntry> findMovements(String accountId, Instant from, Instant to, int offset, int limit) {
        return jdbc.sql("SELECT event_id, sequence_number, occurred_at, event_type, payload_json ->> 'descriptionCode'"
                        + " AS description_code, " + SIGNED_AMOUNT + " AS signed_amount"
                        + " FROM savings_account_events"
                        + " WHERE account_id = :accountId"
                        + " AND event_type IN ('AccountCredited', 'AccountDebited', 'InterestCredited')"
                        + " AND occurred_at >= :from AND occurred_at < :to"
                        + " ORDER BY occurred_at, sequence_number"
                        + " LIMIT :limit OFFSET :offset")
                .param("accountId", UUID.fromString(accountId))
                .param("from", utc(from))
                .param("to", utc(to))
                .param("limit", limit)
                .param("offset", offset)
                .query((rs, row) -> new StatementEntry(
                        rs.getString("event_id"),
                        rs.getLong("sequence_number"),
                        rs.getObject("occurred_at", OffsetDateTime.class).toInstant(),
                        movementType(rs.getString("event_type")),
                        rs.getLong("signed_amount"),
                        rs.getString("description_code")))
                .list();
    }

    private static String movementType(String eventType) {
        return switch (eventType) {
            case "AccountCredited" -> "CREDIT";
            case "AccountDebited" -> "DEBIT";
            default -> "INTEREST";
        };
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}

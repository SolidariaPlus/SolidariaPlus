package com.solidaria.savings.adapter.output.jdbc;

import com.solidaria.savings.application.CommandSupport;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.domain.BusinessDate;
import com.solidaria.savings.domain.event.DomainEvent;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Append-only event store on {@code savings_account_events} (RNF-03-04). The sequence number of each event is
 * the next one of its account; the caller holds the account row lock, and the unique index
 * {@code (account_id, sequence_number)} rejects any writer that does not.
 */
@Repository
public class JdbcAccountEventStoreAdapter implements AccountEventStorePort {

    private final JdbcClient jdbc;
    private final AccountEventSerializer serializer;

    public JdbcAccountEventStoreAdapter(JdbcClient jdbc, JsonMapper mapper) {
        this.jdbc = jdbc;
        this.serializer = new AccountEventSerializer(mapper);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(List<DomainEvent> events) {
        if (events == null || events.isEmpty()) {
            return;
        }
        Map<String, Long> lastSequence = new HashMap<>();
        for (DomainEvent event : events) {
            long sequence = lastSequence.computeIfAbsent(event.accountId(), this::currentSequence) + 1;
            lastSequence.put(event.accountId(), sequence);
            jdbc.sql("""
                            INSERT INTO savings_account_events (
                                event_id, account_id, sequence_number, event_type, payload_json,
                                occurred_at, business_date, correlation_id)
                            VALUES (
                                :eventId, :accountId, :sequence, :eventType, CAST(:payload AS jsonb),
                                :occurredAt, :businessDate, :correlationId)
                            """)
                    .param("eventId", eventId(event, sequence))
                    .param("accountId", UUID.fromString(event.accountId()))
                    .param("sequence", sequence)
                    .param("eventType", event.eventType())
                    .param("payload", serializer.toJson(event))
                    .param("occurredAt", OffsetDateTime.ofInstant(event.occurredAt(), ZoneOffset.UTC))
                    .param(
                            "businessDate",
                            BusinessDate.fromUtcInstant(event.occurredAt()).date())
                    .param("correlationId", event.correlationId())
                    .update();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<DomainEvent> loadEvents(String accountId) {
        return jdbc.sql("""
                        SELECT event_type, payload_json::text AS payload
                        FROM savings_account_events
                        WHERE account_id = :accountId
                        ORDER BY sequence_number
                        """)
                .param("accountId", UUID.fromString(accountId))
                .query((rs, row) -> serializer.fromJson(rs.getString("event_type"), rs.getString("payload")))
                .list();
    }

    private long currentSequence(String accountId) {
        return jdbc.sql("SELECT COALESCE(MAX(sequence_number), 0) FROM savings_account_events WHERE account_id = :id")
                .param("id", UUID.fromString(accountId))
                .query(Long.class)
                .single();
    }

    /**
     * Deterministic id. A movement carries its idempotency key as correlation id, and its id is derived from that key,
     * so the id returned to the caller is the one of the statement; other events use account and sequence.
     */
    private static UUID eventId(DomainEvent event, long sequence) {
        if (event.correlationId() != null && !event.correlationId().equals(event.accountId())) {
            return UUID.fromString(CommandSupport.movementId(event.correlationId()));
        }
        return UUID.nameUUIDFromBytes((event.accountId() + ":" + sequence).getBytes(StandardCharsets.UTF_8));
    }
}

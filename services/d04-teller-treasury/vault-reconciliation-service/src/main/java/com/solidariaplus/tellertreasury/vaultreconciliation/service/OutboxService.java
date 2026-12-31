package com.solidariaplus.tellertreasury.vaultreconciliation.service;

import com.solidariaplus.tellertreasury.vaultreconciliation.model.Uuid7;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Events are stored as CloudEvents in the transaction of the change (ADR-045) and relayed afterwards. */
@Service
public class OutboxService {

    private static final String TOPIC = "vault-reconciliation.events";
    private static final String SOURCE = "/services/vault-reconciliation-service";

    private final JdbcClient jdbc;
    private final JsonMapper mapper;
    private final Clock clock;

    public OutboxService(JdbcClient jdbc, JsonMapper mapper, Clock clock) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.clock = clock;
    }

    public record Pending(UUID eventId, String topic, String key, String payload) {}

    @Transactional(propagation = Propagation.MANDATORY)
    public void append(String event, UUID aggregate, Map<String, Object> data) {
        Instant now = clock.instant();
        UUID id = Uuid7.next(now);
        String type = "ec.solidariaplus.cash." + event + ".v1";
        var envelope = mapper.createObjectNode();
        envelope.put("specversion", "1.0");
        envelope.put("id", id.toString());
        envelope.put("source", SOURCE);
        envelope.put("type", type);
        envelope.put("subject", aggregate.toString());
        envelope.put("time", now.toString());
        envelope.put("datacontenttype", "application/json");
        envelope.put("dataschema", "urn:solidariaplus:schema:cash:" + event + ":v1");
        envelope.put("correlationid", Uuid7.next(now).toString());
        envelope.set("data", mapper.valueToTree(data));
        jdbc.sql("""
                        INSERT INTO outbox (event_id, topic, event_key, event_type, payload, occurred_at)
                        VALUES (:id, :topic, :key, :type, :payload, :at)
                        """)
                .param("id", id)
                .param("topic", TOPIC)
                .param("key", aggregate.toString())
                .param("type", type)
                .param("payload", mapper.writeValueAsString(envelope), Types.OTHER)
                .param("at", now.atOffset(ZoneOffset.UTC))
                .update();
    }

    /**
     * Sends the pending events in order and stops at the first failure. The rows are locked with
     * {@code SKIP LOCKED}: an event can be repeated after a crash but never lost.
     */
    @Transactional
    public void publishPending(int limit, Predicate<Pending> send) {
        for (Pending row : lockPending(limit)) {
            if (!send.test(row)) {
                return;
            }
            jdbc.sql("UPDATE outbox SET published_at = now() WHERE event_id = :id")
                    .param("id", row.eventId())
                    .update();
        }
    }

    private List<Pending> lockPending(int limit) {
        return jdbc.sql("""
                        SELECT event_id, topic, event_key, payload::text AS event FROM outbox
                        WHERE published_at IS NULL
                        ORDER BY occurred_at, event_id LIMIT :limit FOR UPDATE SKIP LOCKED
                        """)
                .param("limit", limit)
                .query((row, index) -> new Pending(
                        row.getObject("event_id", UUID.class),
                        row.getString("topic"),
                        row.getString("event_key"),
                        row.getString("event")))
                .list();
    }
}

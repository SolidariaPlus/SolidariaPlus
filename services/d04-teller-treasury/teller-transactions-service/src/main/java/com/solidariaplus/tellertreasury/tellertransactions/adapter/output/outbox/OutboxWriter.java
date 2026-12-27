package com.solidariaplus.tellertreasury.tellertransactions.adapter.output.outbox;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.OutboundAdapter;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import java.sql.Types;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Stores the whole CloudEvent 1.0, with the trace of the request that produced it. */
@Component
@OutboundAdapter
public class OutboxWriter {

    private static final String SOURCE = "/services/teller-transactions-service";

    private final JdbcClient jdbc;
    private final JsonMapper mapper;
    private final ObjectProvider<Tracer> tracer;

    public OutboxWriter(JdbcClient jdbc, JsonMapper mapper, ObjectProvider<Tracer> tracer) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.tracer = tracer;
    }

    record Message(String topic, String key, String type, Map<String, Object> data) {}

    void write(UUID id, Message message, Instant at) {
        var event = mapper.createObjectNode();
        event.put("specversion", "1.0");
        event.put("id", id.toString());
        event.put("source", SOURCE);
        event.put("type", message.type());
        event.put("subject", message.key());
        event.put("time", at.toString());
        event.put("datacontenttype", "application/json");
        event.put("traceparent", traceparent());
        event.set("data", mapper.valueToTree(message.data()));
        jdbc.sql("""
                        INSERT INTO outbox (event_id, topic, event_key, event_type, payload, occurred_at)
                        VALUES (:id, :topic, :key, :type, :payload, :at)
                        """)
                .param("id", id)
                .param("topic", message.topic())
                .param("key", message.key())
                .param("type", message.type())
                .param("payload", mapper.writeValueAsString(event), Types.OTHER)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .update();
    }

    private String traceparent() {
        Tracer current = tracer.getIfAvailable();
        Span span = current == null ? null : current.currentSpan();
        if (span == null) {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            return "00-%016x%016x-%016x-01".formatted(random.nextLong() | 1, random.nextLong(), random.nextLong() | 1);
        }
        return "00-%s-%s-01".formatted(span.context().traceId(), span.context().spanId());
    }
}

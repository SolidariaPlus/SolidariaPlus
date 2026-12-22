package com.solidaria.savings.adapter.output.outbox;

import com.solidaria.savings.application.OutboxEvent;
import com.solidaria.savings.application.port.output.OutboxPort;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Stages events in {@code outbox_events} in the transaction of the use case (ADR-001): the event exists if and
 * only if the business change commits. The relay publishes them afterwards.
 */
@Repository
public class JdbcOutboxAdapter implements OutboxPort {

    private final JdbcClient jdbc;
    private final OutboxMessageMapper mapper;
    private final ObjectProvider<Tracer> tracer;

    public JdbcOutboxAdapter(JdbcClient jdbc, JsonMapper jsonMapper, ObjectProvider<Tracer> tracer) {
        this.jdbc = jdbc;
        this.mapper = new OutboxMessageMapper(jsonMapper);
        this.tracer = tracer;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(OutboxEvent event) {
        OutboxMessageMapper.Message message = mapper.map(event);
        jdbc.sql("""
                        INSERT INTO outbox_events (
                            event_id, event_type, topic, event_key, payload_json,
                            correlation_id, traceparent, status, occurred_at)
                        VALUES (:id, :type, :topic, :key, CAST(:payload AS jsonb),
                                :correlationId, :traceparent, 'PENDING', :occurredAt)
                        """)
                .param("id", UUID.randomUUID())
                .param("type", event.eventType())
                .param("topic", message.topic())
                .param("key", message.key())
                .param("payload", message.dataJson())
                .param("correlationId", event.correlationId())
                .param("traceparent", currentTraceparent())
                .param("occurredAt", OffsetDateTime.ofInstant(event.occurredAt(), ZoneOffset.UTC))
                .update();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(List<OutboxEvent> events) {
        events.forEach(this::publish);
    }

    /** W3C trace context of the request that staged the event, or null outside a trace. */
    private String currentTraceparent() {
        Tracer current = tracer.getIfAvailable();
        Span span = current == null ? null : current.currentSpan();
        if (span == null) {
            return null;
        }
        return TraceContext.format(span.context().traceId(), span.context().spanId(), true);
    }
}

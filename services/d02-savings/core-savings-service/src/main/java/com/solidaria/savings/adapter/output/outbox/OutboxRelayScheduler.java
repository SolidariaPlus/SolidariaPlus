package com.solidaria.savings.adapter.output.outbox;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Transactional outbox relay (ADR-001). Every {@code savings.outbox.relay.interval-ms} (200 ms) it locks a batch
 * of pending rows with {@code SELECT ... FOR UPDATE SKIP LOCKED}, so replicas of the pod never take the same row,
 * wraps each payload in a CloudEvents 1.0 envelope with the W3C {@code traceparent}, publishes it to Kafka and
 * marks it published in the same transaction.
 *
 * <p>The producer runs with {@code acks=all} and {@code enable.idempotence=true}. A row is marked only after the
 * broker confirmed it; if the broker fails the batch stops and the rest stays pending for the next run. A crash
 * between the confirmation and the commit can publish a row twice, so consumers deduplicate by CloudEvent id.
 */
@Component
@ConditionalOnProperty(name = "savings.outbox.relay.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelayScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxRelayScheduler.class);
    private static final String SOURCE = "/services/core-savings-service";

    private final JdbcClient jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate transaction;
    private final JsonMapper mapper;
    private final int batchSize;
    private final long sendTimeoutMs;

    public OutboxRelayScheduler(
            JdbcClient jdbc,
            KafkaTemplate<String, String> kafka,
            PlatformTransactionManager transactionManager,
            JsonMapper mapper,
            @Value("${savings.outbox.relay.batch-size:100}") int batchSize,
            @Value("${savings.outbox.relay.send-timeout-ms:5000}") long sendTimeoutMs) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.transaction = new TransactionTemplate(transactionManager);
        this.mapper = mapper;
        this.batchSize = batchSize;
        this.sendTimeoutMs = sendTimeoutMs;
    }

    private record PendingRow(
            UUID eventId,
            String eventType,
            String topic,
            String key,
            String payload,
            String correlationId,
            String traceparent,
            OffsetDateTime occurredAt) {}

    @Scheduled(fixedDelayString = "${savings.outbox.relay.interval-ms:200}")
    void poll() {
        try {
            relayBatch();
        } catch (RuntimeException e) {
            LOG.warn("Outbox relay run failed; it will retry on the next tick", e);
        }
    }

    /**
     * Publishes one batch.
     *
     * @return the number of rows published
     */
    public int relayBatch() {
        Integer published = transaction.execute(status -> {
            List<PendingRow> rows = lockPending();
            int done = 0;
            for (PendingRow row : rows) {
                if (!send(row)) {
                    break;
                }
                markPublished(row.eventId());
                done++;
            }
            return done;
        });
        return published == null ? 0 : published;
    }

    private List<PendingRow> lockPending() {
        return jdbc.sql("""
                        SELECT event_id, event_type, topic, event_key, payload_json::text AS payload,
                               correlation_id, traceparent, occurred_at
                        FROM outbox_events
                        WHERE status = 'PENDING'
                        ORDER BY created_at, event_id
                        LIMIT :limit
                        FOR UPDATE SKIP LOCKED
                        """)
                .param("limit", batchSize)
                .query((rs, row) -> new PendingRow(
                        rs.getObject("event_id", UUID.class),
                        rs.getString("event_type"),
                        rs.getString("topic"),
                        rs.getString("event_key"),
                        rs.getString("payload"),
                        rs.getString("correlation_id"),
                        rs.getString("traceparent"),
                        rs.getObject("occurred_at", OffsetDateTime.class)))
                .list();
    }

    private boolean send(PendingRow row) {
        String traceparent = row.traceparent() != null ? row.traceparent() : TraceContext.generate();
        ProducerRecord<String, String> record =
                new ProducerRecord<>(row.topic(), row.key(), envelope(row, traceparent));
        record.headers().add("traceparent", traceparent.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        try {
            kafka.send(record).get(sendTimeoutMs, TimeUnit.MILLISECONDS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException
                | TimeoutException
                | org.springframework.kafka.KafkaException
                | org.apache.kafka.common.KafkaException e) {
            // send() itself fails when the broker is unreachable (no metadata); either way the row stays pending
            LOG.warn("Kafka did not confirm outbox event {}; it stays pending", row.eventId(), e);
            return false;
        }
    }

    /** CloudEvents 1.0 structured JSON, with the distributed tracing extension ({@code traceparent}). */
    private String envelope(PendingRow row, String traceparent) {
        ObjectNode event = mapper.createObjectNode();
        event.put("specversion", "1.0");
        event.put("id", row.eventId().toString());
        event.put("source", SOURCE);
        event.put("type", OutboxMessageMapper.cloudEventType(row.eventType()));
        event.put("subject", row.key());
        event.put("time", row.occurredAt().toInstant().toString());
        event.put("datacontenttype", "application/json");
        event.put("correlationid", row.correlationId());
        event.put("traceparent", traceparent);
        JsonNode data = mapper.readTree(row.payload());
        event.set("data", data);
        return mapper.writeValueAsString(event);
    }

    private void markPublished(UUID eventId) {
        jdbc.sql("UPDATE outbox_events SET status = 'PUBLISHED', published_at = NOW() WHERE event_id = :id")
                .param("id", eventId)
                .update();
    }
}

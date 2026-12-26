package com.solidariaplus.savings.interestandcontributions.adapter.output.outbox;

import com.solidariaplus.savings.interestandcontributions.adapter.config.PersistenceAdapter;
import java.nio.charset.StandardCharsets;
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
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Publishes the pending rows as CloudEvents 1.0. Rows are locked with {@code SKIP LOCKED} and marked only after Kafka
 * confirms them, so an event can be repeated after a crash but never lost. The CronJob pods only store rows.
 */
@Component
@PersistenceAdapter
@ConditionalOnWebApplication
public class OutboxRelayScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxRelayScheduler.class);
    private static final String SOURCE = "/services/interest-and-contributions-service";

    private final JdbcClient jdbc;
    private final KafkaTemplate<Object, Object> kafka;
    private final TransactionTemplate transaction;
    private final JsonMapper mapper;
    private final int batchSize;

    public OutboxRelayScheduler(
            JdbcClient jdbc,
            KafkaTemplate<Object, Object> kafka,
            PlatformTransactionManager transactionManager,
            JsonMapper mapper,
            @Value("${solidaria.contributions.outbox.batch-size:100}") int batchSize) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.transaction = new TransactionTemplate(transactionManager);
        this.mapper = mapper;
        this.batchSize = batchSize;
    }

    private record PendingRow(
            UUID eventId,
            String type,
            String topic,
            String key,
            String payload,
            String traceparent,
            OffsetDateTime occurredAt) {}

    @Scheduled(fixedDelayString = "${solidaria.contributions.outbox.interval-ms:200}")
    void poll() {
        try {
            relayBatch();
        } catch (RuntimeException e) {
            LOG.warn("The outbox relay failed; it retries on the next tick", e);
        }
    }

    private void relayBatch() {
        transaction.executeWithoutResult(status -> {
            for (PendingRow row : lockPending()) {
                if (!send(row)) {
                    break;
                }
                jdbc.sql("UPDATE outbox SET status = 'PUBLISHED', published_at = NOW() WHERE event_id = :id")
                        .param("id", row.eventId())
                        .update();
            }
        });
    }

    private List<PendingRow> lockPending() {
        return jdbc.sql("""
                        SELECT event_id, event_type, topic, event_key, payload::text AS data, traceparent, occurred_at
                        FROM outbox WHERE status = 'PENDING'
                        ORDER BY created_at, event_id LIMIT :limit FOR UPDATE SKIP LOCKED
                        """)
                .param("limit", batchSize)
                .query((row, index) -> new PendingRow(
                        row.getObject("event_id", UUID.class),
                        row.getString("event_type"),
                        row.getString("topic"),
                        row.getString("event_key"),
                        row.getString("data"),
                        row.getString("traceparent"),
                        row.getObject("occurred_at", OffsetDateTime.class)))
                .list();
    }

    private boolean send(PendingRow row) {
        String traceparent = row.traceparent() != null ? row.traceparent() : TraceContext.generate();
        ProducerRecord<Object, Object> record =
                new ProducerRecord<>(row.topic(), row.key(), envelope(row, traceparent));
        record.headers().add("traceparent", traceparent.getBytes(StandardCharsets.UTF_8));
        try {
            kafka.send(record).get(5, TimeUnit.SECONDS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            LOG.warn("Kafka did not confirm outbox event {}; it stays pending", row.eventId(), e);
            return false;
        }
    }

    private String envelope(PendingRow row, String traceparent) {
        ObjectNode event = mapper.createObjectNode();
        event.put("specversion", "1.0");
        event.put("id", row.eventId().toString());
        event.put("source", SOURCE);
        event.put("type", row.type());
        event.put("subject", row.key());
        event.put("time", row.occurredAt().toInstant().toString());
        event.put("datacontenttype", "application/json");
        event.put("traceparent", traceparent);
        event.set("data", mapper.readTree(row.payload()));
        return mapper.writeValueAsString(event);
    }
}

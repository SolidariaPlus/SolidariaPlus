package com.solidariaplus.membership.membermanagement.infrastructure.messaging;

import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Sends the pending outbox rows to Kafka in order; several replicas may run it at once. */
@Component
public class OutboxRelay {
    private static final Logger LOG = LoggerFactory.getLogger(OutboxRelay.class);
    private static final String TOPIC = "member-management.events";

    private final JdbcClient jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final MemberManagementMetrics metrics;

    public OutboxRelay(JdbcClient jdbc, KafkaTemplate<String, String> kafka, MemberManagementMetrics metrics) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.metrics = metrics;
    }

    private record Pending(UUID eventId, String eventType, String key, String payload) {}

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval:1s}")
    @Transactional
    public void relay() {
        long start = System.nanoTime();
        String result = "success";
        for (Pending pending : pending()) {
            if (!send(pending)) {
                // Stop here so that later events of the same key are not sent before this one.
                result = "failure";
                break;
            }
        }
        metrics.setPendingOutbox(jdbc.sql("SELECT count(*) FROM outbox WHERE published_at IS NULL")
                .query(Long.class)
                .single());
        metrics.recordOutboxProcessingDuration(start, result);
    }

    private List<Pending> pending() {
        return jdbc.sql("""
                        SELECT event_id, event_type, event_key, payload FROM outbox
                        WHERE published_at IS NULL ORDER BY created_at, event_id LIMIT 100 FOR UPDATE SKIP LOCKED
                        """)
                .query((row, index) -> new Pending(
                        row.getObject("event_id", UUID.class),
                        row.getString("event_type"),
                        row.getString("event_key"),
                        row.getString("payload")))
                .list();
    }

    private boolean send(Pending pending) {
        ProducerRecord<String, String> record = new ProducerRecord<>(TOPIC, pending.key(), pending.payload());
        record.headers()
                .add("content-type", "application/cloudevents+json".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        try {
            kafka.send(record).get(15, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException | TimeoutException | KafkaException e) {
            metrics.recordOutboxFailure(pending.eventType());
            LOG.error(
                    "Outbox publish failed (event_id={}, event_type={}, error_type={})",
                    pending.eventId(),
                    metrics.eventTypeLabel(pending.eventType()),
                    e.getClass().getSimpleName());
            return false;
        }
        jdbc.sql("UPDATE outbox SET published_at = now() WHERE event_id = :id")
                .param("id", pending.eventId())
                .update();
        if ("EligibilityHeartbeat".equals(pending.eventType())) {
            metrics.heartbeatPublished();
        }
        return true;
    }
}

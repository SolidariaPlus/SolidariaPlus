package com.solidariaplus.membership.membermanagement.infrastructure.messaging;

import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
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

/**
 * Sends the pending outbox rows to Kafka in order. Only one replica sends at a time, so a later
 * version of a member never overtakes an earlier one; every replica refreshes the metrics.
 */
@Component
public class OutboxRelay {
    private static final Logger LOG = LoggerFactory.getLogger(OutboxRelay.class);

    private final JdbcClient jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final MemberManagementMetrics metrics;

    public OutboxRelay(JdbcClient jdbc, KafkaTemplate<String, String> kafka, MemberManagementMetrics metrics) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.metrics = metrics;
    }

    private record Pending(UUID eventId, String topic, String eventType, String key, String payload) {}

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval:1s}")
    @Transactional
    public void relay() {
        long start = System.nanoTime();
        String result = "success";
        if (holdsRelayLock()) {
            for (Pending pending : pending()) {
                if (!send(pending)) {
                    // Stop here so that later events of the same key are not sent before this one.
                    result = "failure";
                    break;
                }
            }
        }
        refreshMetrics();
        metrics.recordOutboxProcessingDuration(start, result);
    }

    /** Released at the end of the transaction. */
    private boolean holdsRelayLock() {
        return jdbc.sql("SELECT pg_try_advisory_xact_lock(hashtext('member-management.outbox'))")
                .query(Boolean.class)
                .single();
    }

    private void refreshMetrics() {
        metrics.setPendingOutbox(jdbc.sql("SELECT count(*) FROM outbox WHERE published_at IS NULL")
                .query(Long.class)
                .single());
        instant("""
                SELECT max(published_at) FROM outbox
                WHERE published_at IS NOT NULL AND event_type = 'EligibilityHeartbeat'
                """).ifPresent(metrics::heartbeatPublished);
        metrics.setOldestPendingEvent(instant("""
                        SELECT min(created_at) FROM outbox
                        WHERE published_at IS NULL AND topic = 'member-management.events'
                          AND event_type <> 'EligibilityHeartbeat'
                        """).orElse(null));
    }

    private Optional<Instant> instant(String aggregate) {
        Timestamp value = jdbc.sql(aggregate)
                .query((row, index) -> Optional.ofNullable(row.getTimestamp(1)))
                .single()
                .orElse(null);
        return Optional.ofNullable(value).map(Timestamp::toInstant);
    }

    private List<Pending> pending() {
        return jdbc.sql("""
                        SELECT event_id, topic, event_type, event_key, payload FROM outbox
                        WHERE published_at IS NULL ORDER BY created_at, event_id LIMIT 100
                        """)
                .query((row, index) -> new Pending(
                        row.getObject("event_id", UUID.class),
                        row.getString("topic"),
                        row.getString("event_type"),
                        row.getString("event_key"),
                        row.getString("payload")))
                .list();
    }

    private boolean send(Pending pending) {
        ProducerRecord<String, String> record = new ProducerRecord<>(pending.topic(), pending.key(), pending.payload());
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
        jdbc.sql("UPDATE outbox SET published_at = clock_timestamp() WHERE event_id = :id")
                .param("id", pending.eventId())
                .update();
        return true;
    }
}

package com.solidariaplus.membership.membermanagement.application.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

@Component
public class MemberManagementMetrics {

    private final MeterRegistry registry;
    private final AtomicLong lastHeartbeatMillis = new AtomicLong(System.currentTimeMillis());
    private final AtomicLong pendingOutbox = new AtomicLong();
    private final AtomicLong parkedOutbox = new AtomicLong();
    private final AtomicLong oldestPendingMillis = new AtomicLong();
    private final AtomicLong consumerLag = new AtomicLong();
    private final AtomicLong lastLagObservationMillis = new AtomicLong();

    public MemberManagementMetrics(MeterRegistry registry) {
        this.registry = registry;
        registry.gauge(
                "member_management_eligibility_heartbeat_age_seconds",
                lastHeartbeatMillis,
                lastHeartbeat -> Math.max(0, (System.currentTimeMillis() - lastHeartbeat.get()) / 1000.0));
        registry.gauge("member_management_outbox_pending", pendingOutbox);
        registry.gauge("member_management_outbox_parked", parkedOutbox);
        registry.gauge(
                "member_management_eligibility_event_delay_seconds",
                oldestPendingMillis,
                oldest -> oldest.get() == 0 ? 0 : Math.max(0, (System.currentTimeMillis() - oldest.get()) / 1000.0));
        registry.gauge("member_management_kafka_consumer_lag_records", consumerLag);
        registry.gauge(
                "member_management_kafka_lag_last_success_timestamp_seconds",
                lastLagObservationMillis,
                lastSuccess -> lastSuccess.get() == 0 ? 0 : lastSuccess.get() / 1000.0);
    }

    /** Instant at which Kafka acknowledged the newest heartbeat of any replica. */
    public void heartbeatPublished(Instant at) {
        lastHeartbeatMillis.set(at.toEpochMilli());
    }

    /** Creation instant of the oldest member event not delivered yet, or {@code null} if none. */
    public void setOldestPendingEvent(Instant createdAt) {
        oldestPendingMillis.set(createdAt == null ? 0 : createdAt.toEpochMilli());
    }

    public void setPendingOutbox(long pending) {
        pendingOutbox.set(pending);
    }

    /** Rows that Kafka can never accept and the relay skips (failed_at set). */
    public void setParkedOutbox(long parked) {
        parkedOutbox.set(parked);
    }

    public void recordOutboxFailure(String eventType) {
        String label = eventTypeLabel(eventType);
        counter("member_management_outbox_publish_failures", "event_type", label)
                .increment();
        if ("ScreeningMatchFound".equals(label)) {
            counter("member_management_screening_failures", "stage", "event_publish")
                    .increment();
        }
    }

    public String eventTypeLabel(String eventType) {
        return switch (eventType) {
            case "MemberRegistered",
                    "MemberAdmitted",
                    "MemberSuspended",
                    "MembershipEnded",
                    "EligibilityChanged",
                    "EligibilityHeartbeat",
                    "AuditRecord",
                    "ScreeningMatchFound" -> eventType;
            default -> "unknown";
        };
    }

    public void recordConsumerResult(String topic, String result) {
        counter("member_management_kafka_consumer_records", "topic", topic, "result", result)
                .increment();
    }

    public void recordKafkaLag(long records) {
        consumerLag.set(records);
        lastLagObservationMillis.set(System.currentTimeMillis());
    }

    public void recordKafkaLagObservationFailure() {
        counter("member_management_kafka_lag_observation_failures", "dependency", "kafka")
                .increment();
    }

    public void recordDependencyFailure(String dependency, String operation) {
        counter("member_management_dependency_failures", "dependency", dependency, "operation", operation)
                .increment();
    }

    public void recordScreeningFailure(String stage) {
        counter("member_management_screening_failures", "stage", stage).increment();
    }

    public void recordCertificateGeneration(String result) {
        counter("member_management_certificate_generation", "result", result).increment();
    }

    public void recordOutboxProcessingDuration(long startNanos, String result) {
        registry.timer("member_management_outbox_processing", "result", result)
                .record(System.nanoTime() - startNanos, TimeUnit.NANOSECONDS);
    }

    private Counter counter(String name, String... tags) {
        return registry.counter(name, tags);
    }
}

package com.solidariaplus.membership.membermanagement.infrastructure.observability;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class MemberManagementMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final MemberManagementMetrics metrics = new MemberManagementMetrics(registry);

    @AfterEach
    void closeRegistry() {
        registry.close();
    }

    @Test
    void recordsHeartbeatFreshnessAndConsumerLag() {
        metrics.heartbeatPublished();
        metrics.recordKafkaLag(17);

        assertThat(registry.get("member_management_eligibility_heartbeat_age_seconds")
                        .gauge()
                        .value())
                .isLessThan(1.0);
        assertThat(registry.get("member_management_kafka_consumer_lag_records")
                        .gauge()
                        .value())
                .isEqualTo(17);
        assertThat(registry.get("member_management_kafka_lag_last_success_timestamp_seconds")
                        .gauge()
                        .value())
                .isGreaterThan(0);
    }

    @Test
    void recordsDependencyAndScreeningFailuresWithBoundedLabels() {
        metrics.recordDependencyFailure("valkey", "read");
        metrics.recordOutboxFailure("ScreeningMatchFound");

        assertThat(registry.get("member_management_dependency_failures")
                        .tag("dependency", "valkey")
                        .tag("operation", "read")
                        .counter()
                        .count())
                .isEqualTo(1);
        assertThat(registry.get("member_management_screening_failures")
                        .tag("stage", "event_publish")
                        .counter()
                        .count())
                .isEqualTo(1);
    }
}

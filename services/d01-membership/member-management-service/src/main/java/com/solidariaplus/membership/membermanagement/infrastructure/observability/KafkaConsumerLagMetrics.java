package com.solidariaplus.membership.membermanagement.infrastructure.observability;

import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.admin.TopicDescription;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class KafkaConsumerLagMetrics {

    private static final Logger LOG = LoggerFactory.getLogger(KafkaConsumerLagMetrics.class);
    private static final List<String> CONSUMER_TOPICS = List.of(
            "smart-kyc-onboarding.events",
            "interest-and-contributions.events",
            "portfolio-recovery.events",
            "identity-access.events");

    private final AdminClient adminClient;
    private final MemberManagementMetrics metrics;
    private final String groupId;
    private final Duration timeout;

    public KafkaConsumerLagMetrics(
            AdminClient adminClient,
            MemberManagementMetrics metrics,
            @Value("${spring.kafka.consumer.group-id}") String groupId,
            @Value("${app.observability.dependency-timeout:5s}") Duration timeout) {
        this.adminClient = adminClient;
        this.metrics = metrics;
        this.groupId = groupId;
        this.timeout = timeout;
    }

    @Scheduled(fixedDelayString = "${app.observability.kafka-lag-refresh:30s}")
    public void refreshConsumerLag() {
        try {
            Map<TopicPartition, OffsetAndMetadata> committedOffsets = adminClient
                    .listConsumerGroupOffsets(groupId)
                    .partitionsToOffsetAndMetadata()
                    .get(timeout.toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS);
            Map<String, TopicDescription> topicDescriptions = adminClient
                    .describeTopics(CONSUMER_TOPICS)
                    .allTopicNames()
                    .get(timeout.toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS);
            Set<TopicPartition> partitions = topicDescriptions.values().stream()
                    .flatMap(description -> description.partitions().stream()
                            .map(partition -> new TopicPartition(description.name(), partition.partition())))
                    .collect(Collectors.toSet());

            Map<TopicPartition, OffsetSpec> latestOffsetRequests = partitions.stream()
                    .collect(Collectors.toMap(partition -> partition, partition -> OffsetSpec.latest()));
            Map<TopicPartition, Long> latestOffsets = adminClient
                    .listOffsets(latestOffsetRequests)
                    .all()
                    .get(timeout.toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS)
                    .entrySet()
                    .stream()
                    .collect(Collectors.toMap(
                            Map.Entry::getKey, entry -> entry.getValue().offset()));

            long lag = partitions.stream()
                    .mapToLong(partition -> Math.max(
                            0,
                            latestOffsets.getOrDefault(partition, 0L)
                                    - committedOffsets
                                            .getOrDefault(partition, new OffsetAndMetadata(0L))
                                            .offset()))
                    .sum();
            metrics.recordKafkaLag(lag);
        } catch (Exception e) {
            metrics.recordKafkaLagObservationFailure();
            LOG.error(
                    "Kafka consumer lag observation failed (error_type={})",
                    e.getClass().getSimpleName());
        }
    }
}

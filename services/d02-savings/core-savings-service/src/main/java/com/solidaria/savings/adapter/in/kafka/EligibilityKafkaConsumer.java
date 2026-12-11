package com.solidaria.savings.adapter.in.kafka;

import com.solidaria.savings.application.command.SyncEligibilityReplicaUseCase;
import com.solidaria.savings.domain.MemberEligibilitySnapshot;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * Kafka consumer for eligibility events.
 * Consumes EligibilityChanged and EligibilityHeartbeat with ordered in-place retry.
 * Out-of-order events with older watermarks are discarded per ADR-093.
 *
 * <p>Retry topics: 1m, 2m, 5m, 15m; DLQ after 5 attempts (ADR-049).
 */
@Component
public class EligibilityKafkaConsumer {

    private final SyncEligibilityReplicaUseCase syncEligibilityUseCase;

    public EligibilityKafkaConsumer(SyncEligibilityReplicaUseCase syncEligibilityUseCase) {
        this.syncEligibilityUseCase = syncEligibilityUseCase;
    }

    @KafkaListener(
            topics = "${kafka.topic.eligibility-events:eligibility-events}",
            groupId = "${kafka.group.eligibility-events:core-savings-eligibility}")
    public void consumeEligibilityChanged(
            @Payload Map<String, Object> payload,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(KafkaHeaders.OFFSET) long offset,
            Acknowledgment ack) {
        try {
            String memberRef = (String) payload.get("memberRef");
            Integer version = (Integer) payload.get("version");
            String changedAt = (String) payload.get("changedAt");

            if (version == null) {
                version = 1;
            }

            var snapshot = new MemberEligibilitySnapshot(memberRef, true, version);
            var command = new SyncEligibilityReplicaUseCase.SyncCommand(
                    memberRef, true, version, changedAt != null ? Instant.parse(changedAt) : Instant.now());

            syncEligibilityUseCase.sync(command);
            ack.acknowledge();
        } catch (Exception e) {
            ack.nack(Duration.ZERO);
        }
    }

    @KafkaListener(
            topics = "${kafka.topic.eligibility-heartbeat:eligibility-heartbeat}",
            groupId = "${kafka.group.eligibility-heartbeat:core-savings-eligibility-heartbeat}")
    public void consumeEligibilityHeartbeat(
            @Payload Map<String, Object> payload,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(KafkaHeaders.OFFSET) long offset,
            Acknowledgment ack) {
        try {
            String memberRef = (String) payload.get("memberRef");
            Integer version = (Integer) payload.get("version");
            String emittedAt = (String) payload.get("emittedAt");

            if (version == null) {
                version = 1;
            }

            var snapshot = new MemberEligibilitySnapshot(memberRef, true, version);
            var command = new SyncEligibilityReplicaUseCase.SyncCommand(
                    memberRef, true, version, emittedAt != null ? Instant.parse(emittedAt) : Instant.now());

            syncEligibilityUseCase.sync(command);
            ack.acknowledge();
        } catch (Exception e) {
            ack.nack(Duration.ZERO);
        }
    }
}

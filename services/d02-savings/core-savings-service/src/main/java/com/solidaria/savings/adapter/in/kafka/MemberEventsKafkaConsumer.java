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
 * Kafka consumer for member-management events.
 * Consumes MemberAdmitted events to initialize eligibility tracking.
 */
@Component
public class MemberEventsKafkaConsumer {

    private final SyncEligibilityReplicaUseCase syncEligibilityUseCase;

    public MemberEventsKafkaConsumer(SyncEligibilityReplicaUseCase syncEligibilityUseCase) {
        this.syncEligibilityUseCase = syncEligibilityUseCase;
    }

    @KafkaListener(
            topics = "${kafka.topic.member-events:member-management.events}",
            groupId = "${kafka.group.member-events:core-savings-member-events}")
    public void consumeMemberAdmitted(
            @Payload Map<String, Object> payload,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(KafkaHeaders.OFFSET) long offset,
            Acknowledgment ack) {
        try {
            String memberRef = (String) payload.get("memberRef");
            String admittedAt = (String) payload.get("admittedAt");

            var snapshot = new MemberEligibilitySnapshot(memberRef, true, 1);
            var command = new SyncEligibilityReplicaUseCase.SyncCommand(
                    memberRef, true, 1, admittedAt != null ? Instant.parse(admittedAt) : Instant.now());

            syncEligibilityUseCase.sync(command);
            ack.acknowledge();
        } catch (Exception e) {
            // NACK for retry
            ack.nack(Duration.ZERO);
        }
    }
}

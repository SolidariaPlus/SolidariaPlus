package com.solidaria.savings.adapter.in.kafka;

import com.solidaria.savings.application.command.RevokeSessionUseCase;
import com.solidaria.savings.application.command.SyncEligibilityReplicaUseCase;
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
 * Kafka consumer for loan-origination events.
 * Consumes LoanClosed events to trigger automatic collateral release (RN-03-19).
 */
@Component
public class LoanEventsKafkaConsumer {

    private final SyncEligibilityReplicaUseCase syncEligibilityUseCase;
    private final RevokeSessionUseCase revokeSessionUseCase;

    public LoanEventsKafkaConsumer(
            SyncEligibilityReplicaUseCase syncEligibilityUseCase, RevokeSessionUseCase revokeSessionUseCase) {
        this.syncEligibilityUseCase = syncEligibilityUseCase;
        this.revokeSessionUseCase = revokeSessionUseCase;
    }

    @KafkaListener(
            topics = "${kafka.topic.loan-events:loan-origination.events}",
            groupId = "${kafka.group.loan-events:core-savings-loan-events}")
    public void consumeLoanClosed(
            @Payload Map<String, Object> payload,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(KafkaHeaders.OFFSET) long offset,
            Acknowledgment ack) {
        try {
            String loanRef = (String) payload.get("loanRef");
            String memberRef = (String) payload.get("memberRef");
            String closedAt = (String) payload.get("closedAt");

            // Automatic collateral release on loan closure (RN-03-19)
            var command = new SyncEligibilityReplicaUseCase.SyncCommand(
                    memberRef, false, 1, closedAt != null ? Instant.parse(closedAt) : Instant.now());

            syncEligibilityUseCase.sync(command);

            // Revoke any active sessions for the member
            // Note: sessionId would come from a separate mapping; using memberRef as placeholder
            revokeSessionUseCase.execute(new RevokeSessionUseCase.RevokeSessionCommand(memberRef));

            ack.acknowledge();
        } catch (Exception e) {
            ack.nack(Duration.ZERO);
        }
    }
}

package com.solidaria.savings.adapter.in.kafka;

import com.solidaria.savings.application.command.RevokeSessionUseCase;
import java.time.Duration;
import java.util.Map;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * Kafka consumer for identity-access events.
 * Consumes SessionRevoked events with a broadcast consumer group per pod replica,
 * so every pod invalidates session IDs within <= 5 seconds (ADR-083).
 */
@Component
public class SessionRevokedKafkaConsumer {

    private final RevokeSessionUseCase revokeSessionUseCase;

    public SessionRevokedKafkaConsumer(RevokeSessionUseCase revokeSessionUseCase) {
        this.revokeSessionUseCase = revokeSessionUseCase;
    }

    @KafkaListener(
            topics = "${kafka.topic.identity-events:identity-access.events}",
            // Broadcast consumer group: each pod has its own group, so every pod
            // receives and processes the session revocation independently.
            groupId = "${kafka.group.session-revoked:core-savings-session-revoked-${spring.application.instance-id:}}")
    public void consumeSessionRevoked(
            @Payload Map<String, Object> payload,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(KafkaHeaders.OFFSET) long offset,
            Acknowledgment ack) {
        try {
            String sessionRef = (String) payload.get("sessionRef");
            String revokedAt = (String) payload.get("revokedAt");

            revokeSessionUseCase.execute(new RevokeSessionUseCase.RevokeSessionCommand(sessionRef));

            ack.acknowledge();
        } catch (Exception e) {
            ack.nack(Duration.ZERO);
        }
    }
}

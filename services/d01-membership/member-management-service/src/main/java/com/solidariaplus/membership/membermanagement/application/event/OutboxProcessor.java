package com.solidariaplus.membership.membermanagement.application.event;

import com.solidariaplus.membership.membermanagement.domain.event.*;
import com.solidariaplus.membership.membermanagement.domain.model.OutboxEvent;
import com.solidariaplus.membership.membermanagement.domain.port.out.KafkaEventPublisher;
import com.solidariaplus.membership.membermanagement.domain.port.out.OutboxRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OutboxProcessor {

    private static final Logger log = LoggerFactory.getLogger(OutboxProcessor.class);
    private static final int BATCH_SIZE = 100;

    private final OutboxRepository outboxRepository;
    private final KafkaEventPublisher kafkaEventPublisher;

    public OutboxProcessor(OutboxRepository outboxRepository, KafkaEventPublisher kafkaEventPublisher) {
        this.outboxRepository = outboxRepository;
        this.kafkaEventPublisher = kafkaEventPublisher;
    }

    @Scheduled(fixedDelay = 1000)
    @Transactional
    public void processOutbox() {
        List<OutboxEvent> events = outboxRepository.findUnpublished(BATCH_SIZE);

        for (OutboxEvent event : events) {
            try {
                publishToKafka(event);
                outboxRepository.markPublished(event.getEventId());
            } catch (Exception e) {
                log.error("Failed to publish event {}: {}", event.getEventId(), e.getMessage(), e);
                // Don't rethrow - let the scheduler retry on next run
            }
        }
    }

    private void publishToKafka(OutboxEvent event) {
        switch (event.getEventType()) {
            case "MemberRegistered" -> kafkaEventPublisher.publish(parseEvent(event, MemberRegistered.class));
            case "MemberAdmitted" -> kafkaEventPublisher.publish(parseEvent(event, MemberAdmitted.class));
            case "MemberSuspended" -> kafkaEventPublisher.publish(parseEvent(event, MemberSuspended.class));
            case "MembershipEnded" -> kafkaEventPublisher.publish(parseEvent(event, MembershipEnded.class));
            case "EligibilityChanged" -> kafkaEventPublisher.publish(parseEvent(event, EligibilityChanged.class));
            case "EligibilityHeartbeat" -> kafkaEventPublisher.publish(parseEvent(event, EligibilityHeartbeat.class));
            case "ScreeningMatchFound" -> kafkaEventPublisher.publish(parseEvent(event, ScreeningMatchFound.class));
            default -> log.warn("Unknown event type: {}", event.getEventType());
        }
    }

    private <T> T parseEvent(OutboxEvent event, Class<T> clazz) {
        // In real implementation, use Jackson ObjectMapper
        throw new UnsupportedOperationException("JSON parsing not implemented");
    }
}

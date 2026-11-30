package com.solidariaplus.membership.membermanagement.application.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import com.solidariaplus.membership.membermanagement.domain.event.EligibilityChanged;
import com.solidariaplus.membership.membermanagement.domain.event.EligibilityHeartbeat;
import com.solidariaplus.membership.membermanagement.domain.event.MemberAdmitted;
import com.solidariaplus.membership.membermanagement.domain.event.MemberRegistered;
import com.solidariaplus.membership.membermanagement.domain.event.MemberSuspended;
import com.solidariaplus.membership.membermanagement.domain.event.MembershipEnded;
import com.solidariaplus.membership.membermanagement.domain.event.ScreeningMatchFound;
import com.solidariaplus.membership.membermanagement.domain.model.OutboxEvent;
import com.solidariaplus.membership.membermanagement.domain.port.output.KafkaEventPublisher;
import com.solidariaplus.membership.membermanagement.domain.port.output.OutboxRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OutboxProcessor {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxProcessor.class);
    private static final int BATCH_SIZE = 100;

    private final OutboxRepository outboxRepository;
    private final KafkaEventPublisher kafkaEventPublisher;
    private final ObjectMapper objectMapper;
    private final MemberManagementMetrics metrics;

    public OutboxProcessor(
            OutboxRepository outboxRepository,
            KafkaEventPublisher kafkaEventPublisher,
            ObjectMapper objectMapper,
            MemberManagementMetrics metrics) {
        this.outboxRepository = outboxRepository;
        this.kafkaEventPublisher = kafkaEventPublisher;
        this.objectMapper = objectMapper;
        this.metrics = metrics;
    }

    @Scheduled(fixedDelay = 1000)
    @Transactional
    public void processOutbox() {
        long startNanos = System.nanoTime();
        try {
            List<OutboxEvent> events = outboxRepository.findUnpublished(BATCH_SIZE);

            for (OutboxEvent event : events) {
                try {
                    publishToKafka(event);
                    outboxRepository.markPublished(event.getEventId());
                    if ("EligibilityHeartbeat".equals(event.getEventType())) {
                        metrics.heartbeatPublished();
                    }
                } catch (Exception e) {
                    metrics.recordOutboxFailure(event.getEventType());
                    LOG.error(
                            "Outbox publish failed (event_id={}, event_type={}, error_type={})",
                            event.getEventId(),
                            metrics.eventTypeLabel(event.getEventType()),
                            e.getClass().getSimpleName());
                }
            }
            metrics.setPendingOutbox(outboxRepository.countUnpublished());
            metrics.recordOutboxProcessingDuration(startNanos, "success");
        } catch (RuntimeException e) {
            metrics.recordOutboxProcessingDuration(startNanos, "failure");
            throw e;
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
            default -> throw new IllegalArgumentException("Unsupported outbox event type");
        }
    }

    private <T> T parseEvent(OutboxEvent event, Class<T> clazz) {
        try {
            return objectMapper.readValue(event.getPayload(), clazz);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Invalid outbox payload for event type " + event.getEventType());
        }
    }
}

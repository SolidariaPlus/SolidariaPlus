package com.solidariaplus.membership.membermanagement.application.event;

import com.solidariaplus.membership.membermanagement.domain.event.*;
import com.solidariaplus.membership.membermanagement.domain.model.OutboxEvent;
import com.solidariaplus.membership.membermanagement.domain.port.out.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.out.OutboxRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DomainEventPublisher implements EventPublisherPort {

    private final OutboxRepository outboxRepository;

    public DomainEventPublisher(OutboxRepository outboxRepository) {
        this.outboxRepository = outboxRepository;
    }

    @Override
    @Transactional
    public void publish(MemberRegistered event) {
        saveToOutbox(event);
    }

    @Override
    @Transactional
    public void publish(MemberAdmitted event) {
        saveToOutbox(event);
    }

    @Override
    @Transactional
    public void publish(MemberSuspended event) {
        saveToOutbox(event);
    }

    @Override
    @Transactional
    public void publish(MembershipEnded event) {
        saveToOutbox(event);
    }

    @Override
    @Transactional
    public void publish(EligibilityChanged event) {
        saveToOutbox(event);
    }

    @Override
    @Transactional
    public void publish(EligibilityHeartbeat event) {
        saveToOutbox(event);
    }

    @Override
    @Transactional
    public void publish(ScreeningMatchFound event) {
        saveToOutbox(event);
    }

    private void saveToOutbox(Object event) {
        OutboxEvent outboxEvent = new OutboxEvent();
        outboxEvent.setEventId(UUID.randomUUID());
        outboxEvent.setEventType(event.getClass().getSimpleName());
        outboxEvent.setPayload(toJson(event));
        outboxEvent.setCreatedAt(Instant.now());
        outboxRepository.save(outboxEvent);
    }

    private String toJson(Object event) {
        // In real implementation, use Jackson ObjectMapper
        return event.toString();
    }
}

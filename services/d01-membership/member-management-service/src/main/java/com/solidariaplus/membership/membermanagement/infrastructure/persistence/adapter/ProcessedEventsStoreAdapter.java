package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.port.output.ProcessedEventsStore;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.ProcessedEventJpaEntity;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.ProcessedEventJpaRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class ProcessedEventsStoreAdapter implements ProcessedEventsStore {

    private final ProcessedEventJpaRepository jpaRepository;

    public ProcessedEventsStoreAdapter(ProcessedEventJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public boolean isProcessed(UUID eventId) {
        return jpaRepository.findByEventId(eventId).isPresent();
    }

    @Override
    public void markProcessed(UUID eventId) {
        ProcessedEventJpaEntity entity = new ProcessedEventJpaEntity();
        entity.setEventId(eventId);
        entity.setProcessedAt(Instant.now());
        jpaRepository.save(entity);
    }
}

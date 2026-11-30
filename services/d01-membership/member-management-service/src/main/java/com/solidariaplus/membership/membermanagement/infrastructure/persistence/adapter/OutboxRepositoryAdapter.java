package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.model.OutboxEvent;
import com.solidariaplus.membership.membermanagement.domain.port.output.OutboxRepository;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.OutboxEventJpaEntity;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.OutboxEventJpaRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

@Component
public class OutboxRepositoryAdapter implements OutboxRepository {

    private final OutboxEventJpaRepository jpaRepository;

    public OutboxRepositoryAdapter(OutboxEventJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public OutboxEvent save(OutboxEvent event) {
        OutboxEventJpaEntity entity = toEntity(event);
        OutboxEventJpaEntity saved = jpaRepository.save(entity);
        return toDomain(saved);
    }

    @Override
    public List<OutboxEvent> findUnpublished(int limit) {
        return jpaRepository.findUnpublished(PageRequest.of(0, limit)).stream()
                .map(this::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public long countUnpublished() {
        return jpaRepository.countByPublishedAtIsNull();
    }

    @Override
    public void markPublished(UUID eventId) {
        jpaRepository.updatePublishedAtByEventId(Instant.now(), eventId);
    }

    private OutboxEventJpaEntity toEntity(OutboxEvent event) {
        OutboxEventJpaEntity entity = new OutboxEventJpaEntity();
        entity.setEventId(event.getEventId());
        entity.setEventType(event.getEventType());
        entity.setPayload(event.getPayload());
        entity.setCreatedAt(event.getCreatedAt());
        entity.setPublishedAt(event.getPublishedAt());
        return entity;
    }

    private OutboxEvent toDomain(OutboxEventJpaEntity entity) {
        OutboxEvent event = new OutboxEvent();
        event.setEventId(entity.getEventId());
        event.setEventType(entity.getEventType());
        event.setPayload(entity.getPayload());
        event.setCreatedAt(entity.getCreatedAt());
        event.setPublishedAt(entity.getPublishedAt());
        return event;
    }
}

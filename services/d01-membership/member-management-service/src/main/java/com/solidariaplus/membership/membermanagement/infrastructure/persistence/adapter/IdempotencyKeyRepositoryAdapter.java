package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.IdempotencyKeyJpaEntity;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.IdempotencyKeyJpaRepository;
import java.time.Instant;
import org.springframework.stereotype.Component;

@Component
public class IdempotencyKeyRepositoryAdapter {

    private final IdempotencyKeyJpaRepository jpaRepository;

    public IdempotencyKeyRepositoryAdapter(IdempotencyKeyJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    public boolean isUsed(String idempotencyKey) {
        return jpaRepository.findByIdempotencyKey(idempotencyKey).isPresent();
    }

    public void markUsed(String idempotencyKey) {
        IdempotencyKeyJpaEntity entity = new IdempotencyKeyJpaEntity();
        entity.setIdempotencyKey(idempotencyKey);
        entity.setCreatedAt(Instant.now());
        jpaRepository.save(entity);
    }
}

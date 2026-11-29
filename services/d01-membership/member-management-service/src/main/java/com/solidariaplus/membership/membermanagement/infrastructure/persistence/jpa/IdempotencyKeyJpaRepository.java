package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface IdempotencyKeyJpaRepository extends JpaRepository<IdempotencyKeyJpaEntity, String> {
    Optional<IdempotencyKeyJpaEntity> findByIdempotencyKey(String idempotencyKey);
}

package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface OutboxEventJpaRepository extends JpaRepository<OutboxEventJpaEntity, UUID> {
    @Query("SELECT o FROM OutboxEventJpaEntity o WHERE o.publishedAt IS NULL ORDER BY o.createdAt ASC")
    List<OutboxEventJpaEntity> findUnpublished(int limit);

    void updatePublishedAtByEventId(Instant publishedAt, UUID eventId);
}

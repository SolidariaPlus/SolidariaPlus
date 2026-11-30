package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface OutboxEventJpaRepository extends JpaRepository<OutboxEventJpaEntity, UUID> {
    @Query("SELECT o FROM OutboxEventJpaEntity o WHERE o.publishedAt IS NULL ORDER BY o.createdAt ASC")
    List<OutboxEventJpaEntity> findUnpublished(Pageable pageable);

    long countByPublishedAtIsNull();

    @Modifying
    @Query("UPDATE OutboxEventJpaEntity o SET o.publishedAt = :publishedAt WHERE o.eventId = :eventId")
    void updatePublishedAtByEventId(@Param("publishedAt") Instant publishedAt, @Param("eventId") UUID eventId);
}

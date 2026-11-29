package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RestrictedListJpaRepository extends JpaRepository<RestrictedListJpaEntity, UUID> {
    List<RestrictedListJpaEntity> findAll();
}

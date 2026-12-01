package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EligibilityJpaRepository extends JpaRepository<EligibilityJpaEntity, UUID> {}

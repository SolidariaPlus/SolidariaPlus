package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
// Underscores are Spring Data property traversal in derived queries.
@SuppressWarnings("checkstyle:MethodName")
public interface EligibilityJpaRepository extends JpaRepository<EligibilityJpaEntity, UUID> {
    Optional<EligibilityJpaEntity> findByMember_MemberId(UUID memberId);

    void deleteByMember_MemberId(UUID memberId);
}

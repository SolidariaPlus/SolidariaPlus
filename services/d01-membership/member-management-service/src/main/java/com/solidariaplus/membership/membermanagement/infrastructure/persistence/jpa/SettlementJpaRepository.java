package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
// Underscores are Spring Data property traversal in derived queries.
@SuppressWarnings("checkstyle:MethodName")
public interface SettlementJpaRepository extends JpaRepository<SettlementJpaEntity, UUID> {
    Optional<SettlementJpaEntity> findByMember_MemberId(UUID memberId);

    List<SettlementJpaEntity> findByMember_MemberIdAndStatus(UUID memberId, String status);
}

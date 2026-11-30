package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
// Underscores are Spring Data property traversal in derived queries.
@SuppressWarnings("checkstyle:MethodName")
public interface ScreeningMatchJpaRepository extends JpaRepository<ScreeningMatchJpaEntity, UUID> {
    Optional<ScreeningMatchJpaEntity> findByRestrictedList_ListIdAndMember_MemberIdAndListEntryRef(
            UUID listId, UUID memberId, String listEntryRef);

    List<ScreeningMatchJpaEntity> findByRestrictedList_ListId(UUID listId);

    List<ScreeningMatchJpaEntity> findByMember_MemberId(UUID memberId);
}

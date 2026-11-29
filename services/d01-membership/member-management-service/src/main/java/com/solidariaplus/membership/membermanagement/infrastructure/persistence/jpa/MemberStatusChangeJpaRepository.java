package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MemberStatusChangeJpaRepository extends JpaRepository<MemberStatusChangeJpaEntity, Long> {
    List<MemberStatusChangeJpaEntity> findByMember_MemberId(UUID memberId);
}

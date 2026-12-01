package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberJpaRepository
        extends JpaRepository<MemberJpaEntity, UUID>, JpaSpecificationExecutor<MemberJpaEntity> {
    boolean existsByIdentityNumberBidx(String identityNumberBidx);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM MemberJpaEntity m WHERE m.memberId = :memberId")
    Optional<MemberJpaEntity> findForUpdate(@Param("memberId") UUID memberId);
}

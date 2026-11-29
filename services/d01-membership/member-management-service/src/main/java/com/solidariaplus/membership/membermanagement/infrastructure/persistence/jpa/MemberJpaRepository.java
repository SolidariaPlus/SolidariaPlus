package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface MemberJpaRepository extends JpaRepository<MemberJpaEntity, UUID> {
    Optional<MemberJpaEntity> findByMemberNumber(String memberNumber);

    Optional<MemberJpaEntity> findByIdentityNumberBidx(String identityNumberBidx);

    @Query("SELECT m FROM MemberJpaEntity m WHERE " + "(:status IS NULL OR m.status = :status) AND "
            + "(:bondType IS NULL OR m.bondType = :bondType) AND "
            + "(:memberNumber IS NULL OR m.memberNumber = :memberNumber) AND "
            + "(:registeredFrom IS NULL OR m.registeredAt >= :registeredFrom) AND "
            + "(:registeredTo IS NULL OR m.registeredAt <= :registeredTo)")
    List<MemberJpaEntity> findWithFilters(
            @Param("status") String status,
            @Param("bondType") String bondType,
            @Param("memberNumber") String memberNumber,
            @Param("registeredFrom") LocalDate registeredFrom,
            @Param("registeredTo") LocalDate registeredTo);

    @Query("SELECT COUNT(m) FROM MemberJpaEntity m WHERE " + "(:status IS NULL OR m.status = :status) AND "
            + "(:bondType IS NULL OR m.bondType = :bondType) AND "
            + "(:memberNumber IS NULL OR m.memberNumber = :memberNumber) AND "
            + "(:registeredFrom IS NULL OR m.registeredAt >= :registeredFrom) AND "
            + "(:registeredTo IS NULL OR m.registeredAt <= :registeredTo)")
    long countWithFilters(
            @Param("status") String status,
            @Param("bondType") String bondType,
            @Param("memberNumber") String memberNumber,
            @Param("registeredFrom") LocalDate registeredFrom,
            @Param("registeredTo") LocalDate registeredTo);
}

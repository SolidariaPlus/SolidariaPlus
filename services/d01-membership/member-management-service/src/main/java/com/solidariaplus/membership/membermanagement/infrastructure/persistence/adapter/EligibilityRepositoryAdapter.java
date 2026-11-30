package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import com.solidariaplus.membership.membermanagement.domain.port.output.EligibilityRepository;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.EligibilityJpaEntity;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.EligibilityJpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class EligibilityRepositoryAdapter implements EligibilityRepository {

    private final EligibilityJpaRepository jpaRepository;

    public EligibilityRepositoryAdapter(EligibilityJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public void save(Eligibility eligibility) {
        // We need to find the entity by memberId
        // In a real implementation, this would be more complex
        // For now, we'll use a custom approach
    }

    @Override
    public Optional<Eligibility> findByMemberId(MemberId memberId) {
        return jpaRepository.findByMember_MemberId(memberId.getValue()).map(this::toDomain);
    }

    @Override
    public void deleteByMemberId(MemberId memberId) {
        jpaRepository.deleteByMember_MemberId(memberId.getValue());
    }

    private Eligibility toDomain(EligibilityJpaEntity entity) {
        List<Restriction> restrictions =
                entity.getRestrictions().stream().map(Restriction::valueOf).collect(Collectors.toList());

        return new Eligibility(
                entity.getVersion(),
                entity.isCanTransact(),
                entity.isCanApplyForCredit(),
                entity.isCanVote(),
                restrictions,
                entity.getEffectiveAt());
    }
}

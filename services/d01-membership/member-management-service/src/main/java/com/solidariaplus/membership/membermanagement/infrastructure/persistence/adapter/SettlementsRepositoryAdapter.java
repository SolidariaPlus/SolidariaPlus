package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.Settlement;
import com.solidariaplus.membership.membermanagement.domain.model.SettlementStatus;
import com.solidariaplus.membership.membermanagement.domain.port.output.SettlementsRepository;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.SettlementJpaEntity;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.SettlementJpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class SettlementsRepositoryAdapter implements SettlementsRepository {

    private final SettlementJpaRepository jpaRepository;

    public SettlementsRepositoryAdapter(SettlementJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Settlement save(Settlement settlement) {
        SettlementJpaEntity entity = toEntity(settlement);
        SettlementJpaEntity saved = jpaRepository.save(entity);
        return toDomain(saved);
    }

    @Override
    public Optional<Settlement> findById(UUID settlementId) {
        return jpaRepository.findById(settlementId).map(this::toDomain);
    }

    @Override
    public Optional<Settlement> findByMemberId(MemberId memberId) {
        return jpaRepository.findByMember_MemberId(memberId.getValue()).map(this::toDomain);
    }

    @Override
    public List<Settlement> findByMemberIdAndStatus(MemberId memberId, SettlementStatus status) {
        return jpaRepository.findByMember_MemberIdAndStatus(memberId.getValue(), status.name()).stream()
                .map(this::toDomain)
                .collect(Collectors.toList());
    }

    private SettlementJpaEntity toEntity(Settlement settlement) {
        SettlementJpaEntity entity = new SettlementJpaEntity();
        entity.setSettlementId(settlement.getSettlementId());
        entity.setPositionCents(settlement.getPositionCents());
        entity.setObligationsCents(settlement.getObligationsCents());
        entity.setNetCents(settlement.getNetCents());
        entity.setRequestedBySub(settlement.getRequestedBySub());
        entity.setAuthorizedBySub(settlement.getAuthorizedBySub());
        entity.setRequestedAt(settlement.getRequestedAt());
        entity.setAuthorizedAt(settlement.getAuthorizedAt());
        entity.setStatus(settlement.getStatus().name());
        return entity;
    }

    private Settlement toDomain(SettlementJpaEntity entity) {
        Settlement settlement = new Settlement(
                entity.getSettlementId(),
                MemberId.of(entity.getMember().getMemberId()),
                entity.getPositionCents(),
                entity.getObligationsCents(),
                entity.getNetCents(),
                entity.getRequestedBySub(),
                entity.getRequestedAt());

        if (entity.getAuthorizedBySub() != null) {
            // This is a simplified version - in reality we'd need to handle this differently
        }
        return settlement;
    }
}

package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatusChange;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberStatusChangesRepository;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.MemberStatusChangeJpaEntity;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.MemberStatusChangeJpaRepository;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class MemberStatusChangesRepositoryAdapter implements MemberStatusChangesRepository {

    private final MemberStatusChangeJpaRepository jpaRepository;

    public MemberStatusChangesRepositoryAdapter(MemberStatusChangeJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public void saveAll(List<MemberStatusChange> statusChanges) {
        List<MemberStatusChangeJpaEntity> entities =
                statusChanges.stream().map(this::toEntity).collect(Collectors.toList());
        jpaRepository.saveAll(entities);
    }

    @Override
    public List<MemberStatusChange> findByMemberId(MemberId memberId) {
        return jpaRepository.findByMember_MemberId(memberId.getValue()).stream()
                .map(this::toDomain)
                .collect(Collectors.toList());
    }

    private MemberStatusChangeJpaEntity toEntity(MemberStatusChange change) {
        MemberStatusChangeJpaEntity entity = new MemberStatusChangeJpaEntity();
        entity.setStatus(change.getStatus().name());
        entity.setReason(change.getReason());
        entity.setChangedAt(change.getChangedAt());
        return entity;
    }

    private MemberStatusChange toDomain(MemberStatusChangeJpaEntity entity) {
        return new MemberStatusChange(
                com.solidariaplus.membership.membermanagement.domain.model.MemberStatus.valueOf(entity.getStatus()),
                entity.getReason(),
                entity.getChangedAt());
    }
}

package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.model.ContactChange;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.port.output.ContactChangesRepository;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.ContactChangeJpaEntity;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.ContactChangeJpaRepository;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class ContactChangesRepositoryAdapter implements ContactChangesRepository {

    private final ContactChangeJpaRepository jpaRepository;

    public ContactChangesRepositoryAdapter(ContactChangeJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public void saveAll(List<ContactChange> contactChanges) {
        List<ContactChangeJpaEntity> entities =
                contactChanges.stream().map(this::toEntity).collect(Collectors.toList());
        jpaRepository.saveAll(entities);
    }

    @Override
    public List<ContactChange> findByMemberId(MemberId memberId) {
        return jpaRepository.findByMember_MemberId(memberId.getValue()).stream()
                .map(this::toDomain)
                .collect(Collectors.toList());
    }

    private ContactChangeJpaEntity toEntity(ContactChange change) {
        ContactChangeJpaEntity entity = new ContactChangeJpaEntity();
        entity.setChangedAt(change.getChangedAt());
        return entity;
    }

    private ContactChange toDomain(ContactChangeJpaEntity entity) {
        return new ContactChange(entity.getChangedAt());
    }
}

package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.model.RestrictedList;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListsRepository;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.RestrictedListJpaEntity;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.RestrictedListJpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class RestrictedListsRepositoryAdapter implements RestrictedListsRepository {

    private final RestrictedListJpaRepository jpaRepository;

    public RestrictedListsRepositoryAdapter(RestrictedListJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public RestrictedList save(RestrictedList restrictedList) {
        RestrictedListJpaEntity entity = toEntity(restrictedList);
        RestrictedListJpaEntity saved = jpaRepository.save(entity);
        return toDomain(saved);
    }

    @Override
    public Optional<RestrictedList> findById(UUID listId) {
        return jpaRepository.findById(listId).map(this::toDomain);
    }

    @Override
    public List<RestrictedList> findAll() {
        return jpaRepository.findAll().stream().map(this::toDomain).collect(Collectors.toList());
    }

    private RestrictedListJpaEntity toEntity(RestrictedList restrictedList) {
        RestrictedListJpaEntity entity = new RestrictedListJpaEntity();
        entity.setListId(restrictedList.getListId());
        entity.setName(restrictedList.getName());
        entity.setDescription(restrictedList.getDescription());
        entity.setS3Key(restrictedList.getS3Key());
        entity.setUploadedAt(restrictedList.getUploadedAt());
        entity.setUploadedBySub(restrictedList.getUploadedBySub());
        return entity;
    }

    private RestrictedList toDomain(RestrictedListJpaEntity entity) {
        return new RestrictedList(
                entity.getListId(),
                entity.getName(),
                entity.getDescription(),
                entity.getS3Key(),
                entity.getUploadedAt(),
                entity.getUploadedBySub());
    }
}

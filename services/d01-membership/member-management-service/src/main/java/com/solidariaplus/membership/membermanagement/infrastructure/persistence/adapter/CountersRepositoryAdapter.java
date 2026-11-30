package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.model.CounterName;
import com.solidariaplus.membership.membermanagement.domain.port.output.CountersRepository;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.CounterJpaEntity;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.CounterJpaRepository;
import org.springframework.stereotype.Component;

@Component
public class CountersRepositoryAdapter implements CountersRepository {

    private final CounterJpaRepository jpaRepository;

    public CountersRepositoryAdapter(CounterJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public long nextValue(CounterName name) {
        CounterJpaEntity entity = jpaRepository.findByNameForUpdate(name.name()).orElseGet(() -> {
            CounterJpaEntity newEntity = new CounterJpaEntity();
            newEntity.setName(name.name());
            newEntity.setValue(0L);
            return jpaRepository.save(newEntity);
        });

        long nextValue = entity.getValue() + 1;
        entity.setValue(nextValue);
        jpaRepository.save(entity);
        return nextValue;
    }
}

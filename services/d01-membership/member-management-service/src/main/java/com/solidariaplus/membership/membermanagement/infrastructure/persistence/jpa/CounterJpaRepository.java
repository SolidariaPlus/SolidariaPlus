package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public interface CounterJpaRepository extends JpaRepository<CounterJpaEntity, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CounterJpaEntity c WHERE c.name = :name")
    Optional<CounterJpaEntity> findByNameForUpdate(String name);

    @Transactional
    @Query("UPDATE CounterJpaEntity c SET c.value = c.value + 1 WHERE c.name = :name")
    void increment(String name);
}

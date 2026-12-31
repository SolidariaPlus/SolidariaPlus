package com.solidariaplus.tellertreasury.vaultreconciliation.repository;

import com.solidariaplus.tellertreasury.vaultreconciliation.model.SessionDifference;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface SessionDifferenceRepository extends JpaRepository<SessionDifference, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SessionDifference> findByDifferenceId(UUID differenceId);
}

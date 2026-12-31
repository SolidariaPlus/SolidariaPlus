package com.solidariaplus.tellertreasury.vaultreconciliation.repository;

import com.solidariaplus.tellertreasury.vaultreconciliation.model.AdjustmentStatus;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.VaultAdjustment;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface VaultAdjustmentRepository extends JpaRepository<VaultAdjustment, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<VaultAdjustment> findByAdjustmentId(UUID adjustmentId);

    List<VaultAdjustment> findByStatusOrderByCreatedAt(AdjustmentStatus status);
}

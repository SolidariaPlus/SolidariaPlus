package com.solidariaplus.tellertreasury.vaultreconciliation.repository;

import com.solidariaplus.tellertreasury.vaultreconciliation.model.VaultMovement;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VaultMovementRepository extends JpaRepository<VaultMovement, UUID> {}

package com.solidariaplus.tellertreasury.vaultreconciliation.repository;

import com.solidariaplus.tellertreasury.vaultreconciliation.model.SessionDifference;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SessionDifferenceRepository extends JpaRepository<SessionDifference, UUID> {}

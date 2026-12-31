package com.solidariaplus.tellertreasury.vaultreconciliation.service;

import com.solidariaplus.tellertreasury.vaultreconciliation.model.AdjustmentDirection;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.AdjustmentStatus;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.BusinessRuleException;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.Vault;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.VaultAdjustment;
import com.solidariaplus.tellertreasury.vaultreconciliation.repository.VaultAdjustmentRepository;
import com.solidariaplus.tellertreasury.vaultreconciliation.repository.VaultMovementRepository;
import com.solidariaplus.tellertreasury.vaultreconciliation.repository.VaultRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A teller asks, the Board authorizes, and only then the vault moves. */
@Service
@Transactional
public class VaultAdjustmentService {

    private final VaultAdjustmentRepository adjustments;
    private final VaultRepository vaults;
    private final VaultMovementRepository movements;
    private final Clock clock;

    public VaultAdjustmentService(
            VaultAdjustmentRepository adjustments,
            VaultRepository vaults,
            VaultMovementRepository movements,
            Clock clock) {
        this.adjustments = adjustments;
        this.vaults = vaults;
        this.movements = movements;
        this.clock = clock;
    }

    public VaultAdjustment request(String teller, AdjustmentDirection direction, long amountCents, String reason) {
        Instant now = clock.instant();
        return adjustments.save(VaultAdjustment.request(direction, amountCents, reason, teller, today(now), now));
    }

    public VaultAdjustment authorize(String boardSub, UUID adjustmentId) {
        VaultAdjustment adjustment = adjustments
                .findByAdjustmentId(adjustmentId)
                .orElseThrow(
                        () -> new BusinessRuleException(BusinessRuleException.Code.NOT_FOUND, "Unknown adjustment"));
        Instant now = clock.instant();
        adjustment.authorize(boardSub, now);
        Vault vault = vaults.findFirstByOrderByName()
                .orElseThrow(() ->
                        new BusinessRuleException(BusinessRuleException.Code.NOT_FOUND, "No vault is registered"));
        movements.save(
                vault.move(adjustment.changeCents(), adjustment.movementReason(), adjustmentId, today(now), now));
        return adjustment;
    }

    @Transactional(readOnly = true)
    public List<VaultAdjustment> pending() {
        return adjustments.findByStatusOrderByCreatedAt(AdjustmentStatus.REQUESTED);
    }

    private static LocalDate today(Instant now) {
        return LocalDate.ofInstant(now, SessionCommandService.BUSINESS_ZONE);
    }
}

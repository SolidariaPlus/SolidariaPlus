package com.solidariaplus.tellertreasury.vaultreconciliation.model;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Cash added to or taken from the vault by two people. */
@Entity
@Table(name = "vault_adjustments")
public class VaultAdjustment {

    @Id
    private UUID adjustmentId;

    @Enumerated(EnumType.STRING)
    private AdjustmentDirection direction;

    private long amountCents;
    private String reason;
    private String requestedBySub;
    private String authorizedBySub;

    @Enumerated(EnumType.STRING)
    private AdjustmentStatus status;

    private LocalDate businessDate;
    private Instant createdAt;
    private Instant authorizedAt;

    protected VaultAdjustment() {}

    public static VaultAdjustment request(
            AdjustmentDirection direction,
            long amountCents,
            String reason,
            String teller,
            LocalDate date,
            Instant now) {
        if (amountCents <= 0 || reason.isBlank()) {
            throw new BusinessRuleException(
                    BusinessRuleException.Code.VALIDATION_FAILED, "A positive amount and a reason are required");
        }
        VaultAdjustment adjustment = new VaultAdjustment();
        adjustment.adjustmentId = Uuid7.next(now);
        adjustment.direction = direction;
        adjustment.amountCents = amountCents;
        adjustment.reason = reason.strip();
        adjustment.requestedBySub = teller;
        adjustment.status = AdjustmentStatus.REQUESTED;
        adjustment.businessDate = date;
        adjustment.createdAt = now;
        return adjustment;
    }

    public void authorize(String boardSub, Instant now) {
        if (status != AdjustmentStatus.REQUESTED) {
            throw new BusinessRuleException(
                    BusinessRuleException.Code.ALREADY_RESOLVED, "The adjustment is already authorized");
        }
        if (boardSub.equals(requestedBySub)) {
            throw new BusinessRuleException(
                    BusinessRuleException.Code.SAME_PERSON_NOT_ALLOWED, "Another person must authorize it");
        }
        authorizedBySub = boardSub;
        authorizedAt = now;
        status = AdjustmentStatus.AUTHORIZED;
    }

    /** Signed change of the vault balance. */
    public long changeCents() {
        return direction == AdjustmentDirection.IN ? amountCents : -amountCents;
    }

    public MovementReason movementReason() {
        return direction == AdjustmentDirection.IN ? MovementReason.ADJUSTMENT_IN : MovementReason.ADJUSTMENT_OUT;
    }

    public UUID adjustmentId() {
        return adjustmentId;
    }

    public AdjustmentDirection direction() {
        return direction;
    }

    public long amountCents() {
        return amountCents;
    }

    public String reason() {
        return reason;
    }

    public AdjustmentStatus status() {
        return status;
    }

    public String requestedBySub() {
        return requestedBySub;
    }

    public String authorizedBySub() {
        return authorizedBySub;
    }

    public LocalDate businessDate() {
        return businessDate;
    }
}

package com.solidariaplus.tellertreasury.vaultreconciliation.model;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Append-only line of the vault history. */
@Entity
@Table(name = "vault_movements")
public class VaultMovement {

    @Id
    private UUID movementId;

    private UUID vaultId;
    private long changeCents;
    private long balanceAfterCents;

    @Enumerated(EnumType.STRING)
    private MovementReason reason;

    private UUID referenceId;
    private LocalDate businessDate;
    private Instant recordedAt;

    protected VaultMovement() {}

    VaultMovement(
            UUID vaultId,
            long changeCents,
            long balanceAfterCents,
            MovementReason reason,
            UUID referenceId,
            LocalDate businessDate,
            Instant recordedAt) {
        this.movementId = Uuid7.next(recordedAt);
        this.vaultId = vaultId;
        this.changeCents = changeCents;
        this.balanceAfterCents = balanceAfterCents;
        this.reason = reason;
        this.referenceId = referenceId;
        this.businessDate = businessDate;
        this.recordedAt = recordedAt;
    }

    public long balanceAfterCents() {
        return balanceAfterCents;
    }
}

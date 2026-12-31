package com.solidariaplus.tellertreasury.vaultreconciliation.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "vaults")
public class Vault {

    @Id
    private UUID vaultId;

    private String name;
    private long balanceCents;
    private Instant updatedAt;

    protected Vault() {}

    public Vault(UUID vaultId, String name, long balanceCents, Instant updatedAt) {
        this.vaultId = vaultId;
        this.name = name;
        this.balanceCents = balanceCents;
        this.updatedAt = updatedAt;
    }

    /** Changes the balance and returns the line of the history (RF-09-07). */
    public VaultMovement move(long changeCents, MovementReason reason, UUID referenceId, LocalDate date, Instant now) {
        long balance = Math.addExact(balanceCents, changeCents);
        if (balance < 0) {
            throw new BusinessRuleException(
                    BusinessRuleException.Code.INSUFFICIENT_VAULT_FUNDS, "The vault does not hold that amount");
        }
        balanceCents = balance;
        updatedAt = now;
        return new VaultMovement(vaultId, changeCents, balance, reason, referenceId, date, now);
    }

    public long balanceCents() {
        return balanceCents;
    }
}

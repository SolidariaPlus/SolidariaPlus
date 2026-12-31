package com.solidariaplus.tellertreasury.vaultreconciliation.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Shortage or overage found at closing (RF-09-05). */
@Entity
@Table(name = "session_differences")
public class SessionDifference {

    @Id
    private UUID differenceId;

    private UUID sessionId;

    @Column(name = "difference_type")
    @Enumerated(EnumType.STRING)
    private DifferenceType type;

    private long amountCents;
    private String justification;

    protected SessionDifference() {}

    SessionDifference(UUID sessionId, long differenceCents, String justification, Instant now) {
        this.differenceId = Uuid7.next(now);
        this.sessionId = sessionId;
        this.type = differenceCents < 0 ? DifferenceType.SHORTAGE : DifferenceType.OVERAGE;
        this.amountCents = Math.abs(differenceCents);
        this.justification = justification;
    }

    public DifferenceType type() {
        return type;
    }

    public long amountCents() {
        return amountCents;
    }
}

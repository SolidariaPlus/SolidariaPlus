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
    private String acknowledgedBySub;
    private Instant acknowledgedAt;
    private String note;

    protected SessionDifference() {}

    SessionDifference(UUID sessionId, long differenceCents, String justification, Instant now) {
        this.differenceId = Uuid7.next(now);
        this.sessionId = sessionId;
        this.type = differenceCents < 0 ? DifferenceType.SHORTAGE : DifferenceType.OVERAGE;
        this.amountCents = Math.abs(differenceCents);
        this.justification = justification;
    }

    /** By the Board, and never by the teller of the session (RF-09-05). */
    public void acknowledge(String boardSub, String tellerSub, String note, Instant now) {
        if (acknowledgedAt != null) {
            throw new BusinessRuleException(
                    BusinessRuleException.Code.ALREADY_RESOLVED, "The difference is already acknowledged");
        }
        if (boardSub.equals(tellerSub)) {
            throw new BusinessRuleException(
                    BusinessRuleException.Code.SAME_PERSON_NOT_ALLOWED, "Another person must acknowledge it");
        }
        acknowledgedBySub = boardSub;
        acknowledgedAt = now;
        this.note = note;
    }

    public UUID differenceId() {
        return differenceId;
    }

    public UUID sessionId() {
        return sessionId;
    }

    public String justification() {
        return justification;
    }

    public Instant acknowledgedAt() {
        return acknowledgedAt;
    }

    public String note() {
        return note;
    }

    public DifferenceType type() {
        return type;
    }

    public long amountCents() {
        return amountCents;
    }
}

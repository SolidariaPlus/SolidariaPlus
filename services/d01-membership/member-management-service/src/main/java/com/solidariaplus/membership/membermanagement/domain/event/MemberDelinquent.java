package com.solidariaplus.membership.membermanagement.domain.event;

import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class MemberDelinquent {
    private final UUID eventId;
    private final MemberId memberId;
    private final UUID loanId;
    private final int daysPastDue;
    private final Instant detectedAt;
    private final Instant occurredAt;

    public MemberDelinquent(UUID eventId, MemberId memberId, UUID loanId, int daysPastDue, Instant detectedAt) {
        this.eventId = Objects.requireNonNull(eventId);
        this.memberId = Objects.requireNonNull(memberId);
        this.loanId = Objects.requireNonNull(loanId);
        this.daysPastDue = daysPastDue;
        this.detectedAt = Objects.requireNonNull(detectedAt);
        this.occurredAt = Instant.now();
    }

    public UUID getEventId() {
        return eventId;
    }

    public MemberId getMemberId() {
        return memberId;
    }

    public UUID getLoanId() {
        return loanId;
    }

    public int getDaysPastDue() {
        return daysPastDue;
    }

    public Instant getDetectedAt() {
        return detectedAt;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getEventType() {
        return "ec.solidariaplus.loans.MemberDelinquent.v1";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        MemberDelinquent that = (MemberDelinquent) o;
        return Objects.equals(eventId, that.eventId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId);
    }
}

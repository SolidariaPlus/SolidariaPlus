package com.solidariaplus.membership.membermanagement.domain.event;

import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class DelinquencyCleared {
    private final UUID eventId;
    private final MemberId memberId;
    private final UUID loanId;
    private final Instant clearedAt;
    private final Instant occurredAt;

    public DelinquencyCleared(UUID eventId, MemberId memberId, UUID loanId, Instant clearedAt) {
        this.eventId = Objects.requireNonNull(eventId);
        this.memberId = Objects.requireNonNull(memberId);
        this.loanId = Objects.requireNonNull(loanId);
        this.clearedAt = Objects.requireNonNull(clearedAt);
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

    public Instant getClearedAt() {
        return clearedAt;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getEventType() {
        return "ec.solidariaplus.loans.DelinquencyCleared.v1";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        DelinquencyCleared that = (DelinquencyCleared) o;
        return Objects.equals(eventId, that.eventId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId);
    }
}

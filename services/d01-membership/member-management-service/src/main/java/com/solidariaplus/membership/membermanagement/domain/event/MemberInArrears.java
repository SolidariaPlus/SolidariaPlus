package com.solidariaplus.membership.membermanagement.domain.event;

import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

public final class MemberInArrears {
    private final UUID eventId;
    private final MemberId memberId;
    private final long arrearsCents;
    private final LocalDate sinceDate;
    private final Instant detectedAt;
    private final Instant occurredAt;

    public MemberInArrears(
            UUID eventId, MemberId memberId, long arrearsCents, LocalDate sinceDate, Instant detectedAt) {
        this.eventId = Objects.requireNonNull(eventId);
        this.memberId = Objects.requireNonNull(memberId);
        this.arrearsCents = arrearsCents;
        this.sinceDate = Objects.requireNonNull(sinceDate);
        this.detectedAt = Objects.requireNonNull(detectedAt);
        this.occurredAt = Instant.now();
    }

    public UUID getEventId() {
        return eventId;
    }

    public MemberId getMemberId() {
        return memberId;
    }

    public long getArrearsCents() {
        return arrearsCents;
    }

    public LocalDate getSinceDate() {
        return sinceDate;
    }

    public Instant getDetectedAt() {
        return detectedAt;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getEventType() {
        return "ec.solidariaplus.deposits.MemberInArrears.v1";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        MemberInArrears that = (MemberInArrears) o;
        return Objects.equals(eventId, that.eventId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId);
    }
}

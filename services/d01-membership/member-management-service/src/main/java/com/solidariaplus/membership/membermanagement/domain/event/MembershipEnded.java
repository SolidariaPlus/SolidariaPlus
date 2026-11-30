package com.solidariaplus.membership.membermanagement.domain.event;

import com.solidariaplus.membership.membermanagement.domain.model.AssemblyMinutes;
import com.solidariaplus.membership.membermanagement.domain.model.EndType;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class MembershipEnded {
    private final UUID eventId;
    private final MemberId memberId;
    private final EndType endType;
    private final AssemblyMinutes assemblyMinutes;
    private final Instant endedAt;
    private final Instant occurredAt;

    public MembershipEnded(MemberId memberId, EndType endType, AssemblyMinutes assemblyMinutes, Instant endedAt) {
        this.eventId = UUID.randomUUID();
        this.memberId = Objects.requireNonNull(memberId);
        this.endType = Objects.requireNonNull(endType);
        this.assemblyMinutes = assemblyMinutes;
        this.endedAt = Objects.requireNonNull(endedAt);
        this.occurredAt = Instant.now();
    }

    public UUID getEventId() {
        return eventId;
    }

    public MemberId getMemberId() {
        return memberId;
    }

    public EndType getEndType() {
        return endType;
    }

    public AssemblyMinutes getAssemblyMinutes() {
        return assemblyMinutes;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getEventType() {
        return "ec.solidariaplus.membership.MembershipEnded.v1";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        MembershipEnded that = (MembershipEnded) o;
        return Objects.equals(eventId, that.eventId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId);
    }
}

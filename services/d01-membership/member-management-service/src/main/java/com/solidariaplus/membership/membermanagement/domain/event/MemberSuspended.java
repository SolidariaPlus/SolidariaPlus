package com.solidariaplus.membership.membermanagement.domain.event;

import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class MemberSuspended {
    private final UUID eventId;
    private final MemberId memberId;
    private final Instant suspendedAt;
    private final Instant occurredAt;

    public MemberSuspended(MemberId memberId, Instant suspendedAt) {
        this.eventId = UUID.randomUUID();
        this.memberId = Objects.requireNonNull(memberId);
        this.suspendedAt = Objects.requireNonNull(suspendedAt);
        this.occurredAt = Instant.now();
    }

    public UUID getEventId() {
        return eventId;
    }

    public MemberId getMemberId() {
        return memberId;
    }

    public Instant getSuspendedAt() {
        return suspendedAt;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getEventType() {
        return "ec.solidariaplus.membership.MemberSuspended.v1";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        MemberSuspended that = (MemberSuspended) o;
        return Objects.equals(eventId, that.eventId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId);
    }
}

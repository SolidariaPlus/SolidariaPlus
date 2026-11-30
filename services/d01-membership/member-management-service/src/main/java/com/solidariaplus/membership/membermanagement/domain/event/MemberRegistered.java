package com.solidariaplus.membership.membermanagement.domain.event;

import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.MemberNumber;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class MemberRegistered {
    private final UUID eventId;
    private final MemberId memberId;
    private final MemberNumber memberNumber;
    private final BondType bondType;
    private final Instant registeredAt;
    private final Instant occurredAt;

    public MemberRegistered(MemberId memberId, MemberNumber memberNumber, BondType bondType, Instant registeredAt) {
        this.eventId = UUID.randomUUID();
        this.memberId = Objects.requireNonNull(memberId);
        this.memberNumber = Objects.requireNonNull(memberNumber);
        this.bondType = Objects.requireNonNull(bondType);
        this.registeredAt = Objects.requireNonNull(registeredAt);
        this.occurredAt = Instant.now();
    }

    public UUID getEventId() {
        return eventId;
    }

    public MemberId getMemberId() {
        return memberId;
    }

    public MemberNumber getMemberNumber() {
        return memberNumber;
    }

    public BondType getBondType() {
        return bondType;
    }

    public Instant getRegisteredAt() {
        return registeredAt;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getEventType() {
        return "ec.solidariaplus.membership.MemberRegistered.v1";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        MemberRegistered that = (MemberRegistered) o;
        return Objects.equals(eventId, that.eventId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId);
    }
}

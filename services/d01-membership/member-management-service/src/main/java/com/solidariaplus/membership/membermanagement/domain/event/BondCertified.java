package com.solidariaplus.membership.membermanagement.domain.event;

import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class BondCertified {
    private final UUID eventId;
    private final MemberId memberId;
    private final UUID kycFileId;
    private final BondType bondType;
    private final Instant decidedAt;
    private final Instant occurredAt;

    public BondCertified(UUID eventId, MemberId memberId, UUID kycFileId, BondType bondType, Instant decidedAt) {
        this.eventId = Objects.requireNonNull(eventId);
        this.memberId = Objects.requireNonNull(memberId);
        this.kycFileId = Objects.requireNonNull(kycFileId);
        this.bondType = Objects.requireNonNull(bondType);
        this.decidedAt = Objects.requireNonNull(decidedAt);
        this.occurredAt = Instant.now();
    }

    public UUID getEventId() {
        return eventId;
    }

    public MemberId getMemberId() {
        return memberId;
    }

    public UUID getKycFileId() {
        return kycFileId;
    }

    public BondType getBondType() {
        return bondType;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getEventType() {
        return "ec.solidariaplus.membership.BondCertified.v1";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        BondCertified that = (BondCertified) o;
        return Objects.equals(eventId, that.eventId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId);
    }
}

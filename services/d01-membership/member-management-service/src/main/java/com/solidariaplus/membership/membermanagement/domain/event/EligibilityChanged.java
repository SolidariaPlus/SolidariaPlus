package com.solidariaplus.membership.membermanagement.domain.event;

import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class EligibilityChanged {
    private final UUID eventId;
    private final MemberId memberId;
    private final int version;
    private final boolean canTransact;
    private final boolean canApplyForCredit;
    private final boolean canVote;
    private final List<Restriction> restrictions;
    private final Instant effectiveAt;
    private final Instant occurredAt;

    public EligibilityChanged(MemberId memberId, Eligibility eligibility) {
        this.eventId = UUID.randomUUID();
        this.memberId = Objects.requireNonNull(memberId);
        this.version = eligibility.getVersion();
        this.canTransact = eligibility.isCanTransact();
        this.canApplyForCredit = eligibility.isCanApplyForCredit();
        this.canVote = eligibility.isCanVote();
        this.restrictions = eligibility.getRestrictions();
        this.effectiveAt = eligibility.getEffectiveAt();
        this.occurredAt = Instant.now();
    }

    public UUID getEventId() {
        return eventId;
    }

    public MemberId getMemberId() {
        return memberId;
    }

    public int getVersion() {
        return version;
    }

    public boolean isCanTransact() {
        return canTransact;
    }

    public boolean isCanApplyForCredit() {
        return canApplyForCredit;
    }

    public boolean isCanVote() {
        return canVote;
    }

    public List<Restriction> getRestrictions() {
        return restrictions;
    }

    public Instant getEffectiveAt() {
        return effectiveAt;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getEventType() {
        return "ec.solidariaplus.membership.EligibilityChanged.v1";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        EligibilityChanged that = (EligibilityChanged) o;
        return Objects.equals(eventId, that.eventId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId);
    }
}

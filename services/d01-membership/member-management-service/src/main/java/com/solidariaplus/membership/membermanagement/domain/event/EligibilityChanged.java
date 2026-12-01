package com.solidariaplus.membership.membermanagement.domain.event;

import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EligibilityChanged(
        UUID memberId,
        int version,
        boolean canTransact,
        boolean canApplyForCredit,
        boolean canVote,
        List<Restriction> restrictions,
        Instant effectiveAt)
        implements DomainEvent {

    public static EligibilityChanged of(UUID memberId, Eligibility eligibility) {
        return new EligibilityChanged(
                memberId,
                eligibility.version(),
                eligibility.canTransact(),
                eligibility.canApplyForCredit(),
                eligibility.canVote(),
                eligibility.restrictions(),
                eligibility.effectiveAt());
    }

    @Override
    public String key() {
        return memberId.toString();
    }
}

package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Rights of a member at a point in time; {@code version} grows by one per change (ADR-001). */
public record Eligibility(
        int version,
        boolean canTransact,
        boolean canApplyForCredit,
        boolean canVote,
        List<Restriction> restrictions,
        Instant effectiveAt) {

    public Eligibility {
        restrictions = List.copyOf(restrictions);
        Objects.requireNonNull(effectiveAt);
    }
}

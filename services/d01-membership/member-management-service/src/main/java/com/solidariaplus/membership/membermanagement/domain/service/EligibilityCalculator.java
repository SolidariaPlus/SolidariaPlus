package com.solidariaplus.membership.membermanagement.domain.service;

import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Single source of the eligibility rules (RF-01-08). */
public final class EligibilityCalculator {
    private static final Set<Restriction> STATUS_RESTRICTIONS =
            EnumSet.of(Restriction.PENDING, Restriction.SUSPENDED, Restriction.EXCLUDED, Restriction.WITHDRAWN);

    private EligibilityCalculator() {}

    /**
     * Combines the restriction of the status with those reported by other domains; status
     * restrictions present in {@code current} are replaced.
     */
    public static Eligibility derive(MemberStatus status, Set<Restriction> current, int version, Instant effectiveAt) {
        Set<Restriction> restrictions = EnumSet.noneOf(Restriction.class);
        restrictions.addAll(current);
        restrictions.removeAll(STATUS_RESTRICTIONS);
        if (status != MemberStatus.ACTIVE) {
            restrictions.add(Restriction.valueOf(status.name()));
        }
        boolean canVote = restrictions.stream().noneMatch(STATUS_RESTRICTIONS::contains);
        boolean canTransact = canVote
                && !restrictions.contains(Restriction.CONTRIBUTION_ARREARS)
                && !restrictions.contains(Restriction.SETTLEMENT_IN_PROGRESS);
        return new Eligibility(
                version, canTransact, restrictions.isEmpty(), canVote, List.copyOf(restrictions), effectiveAt);
    }
}

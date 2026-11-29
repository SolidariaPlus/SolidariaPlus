package com.solidariaplus.membership.membermanagement.domain.service;

import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class EligibilityCalculator {

    private EligibilityCalculator() {}

    public static Eligibility calculateFromStatus(MemberStatus status, Instant effectiveAt) {
        return switch (status) {
            case PENDING -> new Eligibility(1, false, false, false, List.of(Restriction.PENDING), effectiveAt);
            case ACTIVE -> new Eligibility(1, true, true, true, List.of(), effectiveAt);
            case SUSPENDED -> new Eligibility(1, false, false, false, List.of(Restriction.SUSPENDED), effectiveAt);
            case EXCLUDED -> new Eligibility(1, false, false, false, List.of(Restriction.EXCLUDED), effectiveAt);
            case WITHDRAWN -> new Eligibility(1, false, false, false, List.of(Restriction.WITHDRAWN), effectiveAt);
        };
    }

    public static Eligibility calculateWithRestrictions(
            MemberStatus status, List<Restriction> additionalRestrictions, Instant effectiveAt) {
        Eligibility base = calculateFromStatus(status, effectiveAt);
        List<Restriction> allRestrictions = new ArrayList<>(base.getRestrictions());
        allRestrictions.addAll(additionalRestrictions);

        return new Eligibility(
                base.getVersion(),
                calculateCanTransact(allRestrictions),
                calculateCanApplyForCredit(allRestrictions),
                calculateCanVote(allRestrictions),
                allRestrictions,
                effectiveAt);
    }

    public static Eligibility recalculate(Member member, Instant effectiveAt) {
        List<Restriction> restrictions = new ArrayList<>();

        // Add status-based restriction
        restrictions.add(statusToRestriction(member.getStatus()));

        // Add contribution arrears restriction if applicable
        if (member.getEligibility().getRestrictions().contains(Restriction.CONTRIBUTION_ARREARS)) {
            restrictions.add(Restriction.CONTRIBUTION_ARREARS);
        }

        // Add credit delinquency restriction if applicable
        if (member.getEligibility().getRestrictions().contains(Restriction.CREDIT_DELINQUENCY)) {
            restrictions.add(Restriction.CREDIT_DELINQUENCY);
        }

        // Add settlement in progress restriction if applicable
        if (member.getEligibility().getRestrictions().contains(Restriction.SETTLEMENT_IN_PROGRESS)) {
            restrictions.add(Restriction.SETTLEMENT_IN_PROGRESS);
        }

        return new Eligibility(
                member.getEligibility().getVersion() + 1,
                calculateCanTransact(restrictions),
                calculateCanApplyForCredit(restrictions),
                calculateCanVote(restrictions),
                restrictions,
                effectiveAt);
    }

    private static Restriction statusToRestriction(MemberStatus status) {
        return switch (status) {
            case PENDING -> Restriction.PENDING;
            case SUSPENDED -> Restriction.SUSPENDED;
            case EXCLUDED -> Restriction.EXCLUDED;
            case WITHDRAWN -> Restriction.WITHDRAWN;
            case ACTIVE -> null; // No restriction for ACTIVE
        };
    }

    private static boolean calculateCanTransact(List<Restriction> restrictions) {
        return restrictions.stream()
                .noneMatch(r -> r == Restriction.PENDING
                        || r == Restriction.SUSPENDED
                        || r == Restriction.EXCLUDED
                        || r == Restriction.WITHDRAWN
                        || r == Restriction.CONTRIBUTION_ARREARS
                        || r == Restriction.SETTLEMENT_IN_PROGRESS);
    }

    private static boolean calculateCanApplyForCredit(List<Restriction> restrictions) {
        return restrictions.stream()
                .noneMatch(r -> r == Restriction.PENDING
                        || r == Restriction.SUSPENDED
                        || r == Restriction.EXCLUDED
                        || r == Restriction.WITHDRAWN
                        || r == Restriction.CONTRIBUTION_ARREARS
                        || r == Restriction.CREDIT_DELINQUENCY
                        || r == Restriction.SETTLEMENT_IN_PROGRESS);
    }

    private static boolean calculateCanVote(List<Restriction> restrictions) {
        return restrictions.stream()
                .noneMatch(r -> r == Restriction.PENDING
                        || r == Restriction.SUSPENDED
                        || r == Restriction.EXCLUDED
                        || r == Restriction.WITHDRAWN);
    }
}

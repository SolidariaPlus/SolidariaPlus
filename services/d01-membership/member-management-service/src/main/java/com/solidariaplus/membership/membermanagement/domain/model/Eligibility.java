package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public final class Eligibility {
    private final int version;
    private final boolean canTransact;
    private final boolean canApplyForCredit;
    private final boolean canVote;
    private final List<Restriction> restrictions;
    private final Instant effectiveAt;

    public Eligibility(
            int version,
            boolean canTransact,
            boolean canApplyForCredit,
            boolean canVote,
            List<Restriction> restrictions,
            Instant effectiveAt) {
        this.version = version;
        this.canTransact = canTransact;
        this.canApplyForCredit = canApplyForCredit;
        this.canVote = canVote;
        this.restrictions = Collections.unmodifiableList(restrictions != null ? restrictions : List.of());
        this.effectiveAt = Objects.requireNonNull(effectiveAt, "EffectiveAt cannot be null");
    }

    public static Eligibility initial() {
        return new Eligibility(1, false, false, false, List.of(Restriction.PENDING), Instant.now());
    }

    public static Eligibility active() {
        return new Eligibility(1, true, true, true, List.of(), Instant.now());
    }

    public static Eligibility suspended() {
        return new Eligibility(1, false, false, false, List.of(Restriction.SUSPENDED), Instant.now());
    }

    public static Eligibility excluded() {
        return new Eligibility(1, false, false, false, List.of(Restriction.EXCLUDED), Instant.now());
    }

    public static Eligibility withdrawn() {
        return new Eligibility(1, false, false, false, List.of(Restriction.WITHDRAWN), Instant.now());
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

    public Eligibility withVersion(int version) {
        return new Eligibility(version, canTransact, canApplyForCredit, canVote, restrictions, effectiveAt);
    }

    public Eligibility withEffectiveAt(Instant effectiveAt) {
        return new Eligibility(version, canTransact, canApplyForCredit, canVote, restrictions, effectiveAt);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Eligibility that = (Eligibility) o;
        return version == that.version
                && canTransact == that.canTransact
                && canApplyForCredit == that.canApplyForCredit
                && canVote == that.canVote
                && Objects.equals(restrictions, that.restrictions)
                && Objects.equals(effectiveAt, that.effectiveAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(version, canTransact, canApplyForCredit, canVote, restrictions, effectiveAt);
    }

    @Override
    public String toString() {
        return "Eligibility{version=" + version + ", canTransact=" + canTransact + ", canApplyForCredit="
                + canApplyForCredit + ", canVote=" + canVote + ", restrictions=" + restrictions + ", effectiveAt="
                + effectiveAt + '}';
    }
}

package com.solidariaplus.membership.membermanagement.domain.model;

import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.service.EligibilityCalculator;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Member aggregate: lifecycle (RF-01-01 to RF-01-07) and eligibility (RF-01-08). */
public final class Member {
    private final UUID memberId;
    private final String memberNumber;
    private final BondType bondType;
    private final Instant registeredAt;
    private MemberStatus status;
    private LocalDate admissionDate;
    private Integer certificateNumber;
    private Instant bondCertifiedAt;
    private Eligibility eligibility;
    private PersonalData personalData;
    private final List<MemberStatusChange> pendingStatusChanges = new ArrayList<>();
    private final List<Instant> pendingContactChanges = new ArrayList<>();

    /** Persisted form of the aggregate. */
    public record State(
            UUID memberId,
            String memberNumber,
            BondType bondType,
            Instant registeredAt,
            MemberStatus status,
            LocalDate admissionDate,
            Integer certificateNumber,
            Instant bondCertifiedAt,
            Eligibility eligibility,
            PersonalData personalData) {}

    private Member(State state) {
        this.memberId = Objects.requireNonNull(state.memberId());
        this.memberNumber = Objects.requireNonNull(state.memberNumber());
        this.bondType = Objects.requireNonNull(state.bondType());
        this.registeredAt = Objects.requireNonNull(state.registeredAt());
        this.status = Objects.requireNonNull(state.status());
        this.admissionDate = state.admissionDate();
        this.certificateNumber = state.certificateNumber();
        this.bondCertifiedAt = state.bondCertifiedAt();
        this.eligibility = Objects.requireNonNull(state.eligibility());
        this.personalData = Objects.requireNonNull(state.personalData());
    }

    public static Member register(
            UUID memberId, String memberNumber, BondType bondType, PersonalData personalData, Instant at) {
        Member member = new Member(new State(
                memberId,
                memberNumber,
                bondType,
                at,
                MemberStatus.PENDING,
                null,
                null,
                null,
                EligibilityCalculator.derive(MemberStatus.PENDING, Set.of(), 1, at),
                personalData));
        member.pendingStatusChanges.add(new MemberStatusChange(MemberStatus.PENDING, "Candidate registered", at));
        return member;
    }

    public static Member reconstitute(State state) {
        return new Member(state);
    }

    public void certifyBond(Instant at) {
        require(MemberStatus.PENDING);
        if (bondCertifiedAt == null) {
            bondCertifiedAt = at;
        }
    }

    public void admit(int certificate, LocalDate date, Instant at) {
        require(MemberStatus.PENDING);
        if (bondCertifiedAt == null) {
            throw new DomainException(ErrorCode.BOND_NOT_CERTIFIED);
        }
        certificateNumber = certificate;
        admissionDate = Objects.requireNonNull(date);
        transitionTo(MemberStatus.ACTIVE, "Member admitted by Board", at);
    }

    public void reject(String reason, Instant at) {
        require(MemberStatus.PENDING);
        transitionTo(MemberStatus.WITHDRAWN, reason, at);
    }

    public void suspend(Instant at) {
        require(MemberStatus.ACTIVE);
        transitionTo(MemberStatus.SUSPENDED, "Member suspended by Board", at);
    }

    public void reinstate(Instant at) {
        require(MemberStatus.SUSPENDED);
        transitionTo(MemberStatus.ACTIVE, "Member reinstated by Board", at);
    }

    public void exclude(AssemblyMinutes minutes, Instant at) {
        require(MemberStatus.ACTIVE, MemberStatus.SUSPENDED);
        transitionTo(MemberStatus.EXCLUDED, "Member excluded by Assembly, minutes " + minutes.number(), at);
    }

    /** Starts the withdrawal: the member may not transact while it is settled. */
    public void startSettlement(Instant at) {
        require(MemberStatus.ACTIVE, MemberStatus.SUSPENDED);
        if (!addRestriction(Restriction.SETTLEMENT_IN_PROGRESS, at)) {
            throw new DomainException(ErrorCode.MEMBER_NOT_ELIGIBLE);
        }
    }

    public void withdraw(Instant at) {
        require(MemberStatus.ACTIVE, MemberStatus.SUSPENDED);
        Set<Restriction> restrictions = currentRestrictions();
        restrictions.remove(Restriction.SETTLEMENT_IN_PROGRESS);
        status = MemberStatus.WITHDRAWN;
        recalculate(restrictions, at);
        pendingStatusChanges.add(new MemberStatusChange(status, "Member withdrew voluntarily", at));
    }

    /** A {@code null} value keeps the current one. */
    public void updateContact(String phoneEnc, String emailEnc, String addressEnc, Instant at) {
        require(MemberStatus.PENDING, MemberStatus.ACTIVE, MemberStatus.SUSPENDED);
        personalData = personalData.withContact(phoneEnc, emailEnc, addressEnc);
        pendingContactChanges.add(at);
    }

    /** Adds a restriction reported by another domain; returns whether the eligibility changed. */
    public boolean addRestriction(Restriction restriction, Instant at) {
        Set<Restriction> restrictions = currentRestrictions();
        if (!restrictions.add(restriction)) {
            return false;
        }
        recalculate(restrictions, at);
        return true;
    }

    /** Lifts a restriction reported by another domain; returns whether the eligibility changed. */
    public boolean removeRestriction(Restriction restriction, Instant at) {
        Set<Restriction> restrictions = currentRestrictions();
        if (!restrictions.remove(restriction)) {
            return false;
        }
        recalculate(restrictions, at);
        return true;
    }

    private void require(MemberStatus... allowed) {
        for (MemberStatus candidate : allowed) {
            if (status == candidate) {
                return;
            }
        }
        throw new DomainException(ErrorCode.MEMBER_NOT_ELIGIBLE);
    }

    private void transitionTo(MemberStatus target, String reason, Instant at) {
        status = target;
        recalculate(currentRestrictions(), at);
        pendingStatusChanges.add(new MemberStatusChange(target, reason, at));
    }

    private Set<Restriction> currentRestrictions() {
        Set<Restriction> restrictions = EnumSet.noneOf(Restriction.class);
        restrictions.addAll(eligibility.restrictions());
        return restrictions;
    }

    private void recalculate(Set<Restriction> restrictions, Instant at) {
        eligibility = EligibilityCalculator.derive(status, restrictions, eligibility.version() + 1, at);
    }

    /** Returns and clears the status changes that are not persisted yet. */
    public List<MemberStatusChange> drainStatusChanges() {
        List<MemberStatusChange> changes = List.copyOf(pendingStatusChanges);
        pendingStatusChanges.clear();
        return changes;
    }

    /** Returns and clears the contact change instants that are not persisted yet. */
    public List<Instant> drainContactChanges() {
        List<Instant> changes = List.copyOf(pendingContactChanges);
        pendingContactChanges.clear();
        return changes;
    }

    public State state() {
        return new State(
                memberId,
                memberNumber,
                bondType,
                registeredAt,
                status,
                admissionDate,
                certificateNumber,
                bondCertifiedAt,
                eligibility,
                personalData);
    }

    public UUID memberId() {
        return memberId;
    }

    public String memberNumber() {
        return memberNumber;
    }

    public BondType bondType() {
        return bondType;
    }

    public Instant registeredAt() {
        return registeredAt;
    }

    public MemberStatus status() {
        return status;
    }

    public LocalDate admissionDate() {
        return admissionDate;
    }

    public Integer certificateNumber() {
        return certificateNumber;
    }

    public Eligibility eligibility() {
        return eligibility;
    }
}

package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public final class Member {
    private final MemberId memberId;
    private final MemberNumber memberNumber;
    private final BondType bondType;
    private MemberStatus status;
    private LocalDate admissionDate;
    private CertificateNumber certificateNumber;
    private final Instant registeredAt;
    private Eligibility eligibility;
    private String fullNameEnc;
    private String identityNumberEnc;
    private String identityNumberBidx;
    private String phoneEnc;
    private String emailEnc;
    private String addressEnc;
    private final List<MemberStatusChange> statusChanges;
    private final List<ContactChange> contactChanges;
    private int version;

    private Member(
            MemberId memberId,
            MemberNumber memberNumber,
            BondType bondType,
            String fullNameEnc,
            String identityNumberEnc,
            String identityNumberBidx,
            String phoneEnc,
            String emailEnc,
            String addressEnc,
            Instant registeredAt) {
        this.memberId = Objects.requireNonNull(memberId);
        this.memberNumber = Objects.requireNonNull(memberNumber);
        this.bondType = Objects.requireNonNull(bondType);
        this.status = MemberStatus.PENDING;
        this.registeredAt = Objects.requireNonNull(registeredAt);
        this.eligibility = Eligibility.initial();
        this.fullNameEnc = Objects.requireNonNull(fullNameEnc);
        this.identityNumberEnc = Objects.requireNonNull(identityNumberEnc);
        this.identityNumberBidx = Objects.requireNonNull(identityNumberBidx);
        this.phoneEnc = Objects.requireNonNull(phoneEnc);
        this.emailEnc = Objects.requireNonNull(emailEnc);
        this.addressEnc = Objects.requireNonNull(addressEnc);
        this.statusChanges = new ArrayList<>();
        this.contactChanges = new ArrayList<>();
        this.version = 0;
    }

    public static Member registerCandidate(
            MemberId memberId,
            MemberNumber memberNumber,
            BondType bondType,
            String fullNameEnc,
            String identityNumberEnc,
            String identityNumberBidx,
            String phoneEnc,
            String emailEnc,
            String addressEnc,
            Instant registeredAt) {
        Member member = new Member(
                memberId,
                memberNumber,
                bondType,
                fullNameEnc,
                identityNumberEnc,
                identityNumberBidx,
                phoneEnc,
                emailEnc,
                addressEnc,
                registeredAt);
        member.recordStatusChange(MemberStatus.PENDING, "Candidate registered");
        return member;
    }

    public void admit(CertificateNumber certificateNumber, LocalDate admissionDate, Instant admittedAt) {
        if (status != MemberStatus.PENDING) {
            throw new IllegalStateException("Only PENDING members can be admitted");
        }
        this.certificateNumber = Objects.requireNonNull(certificateNumber);
        this.admissionDate = Objects.requireNonNull(admissionDate);
        this.status = MemberStatus.ACTIVE;
        this.eligibility =
                Eligibility.active().withVersion(eligibility.getVersion() + 1).withEffectiveAt(admittedAt);
        recordStatusChange(MemberStatus.ACTIVE, "Member admitted by Board");
        this.version++;
    }

    public void reject(Instant rejectedAt) {
        if (status != MemberStatus.PENDING) {
            throw new IllegalStateException("Only PENDING candidates can be rejected");
        }
        this.status = MemberStatus.WITHDRAWN;
        this.eligibility = Eligibility.withdrawn()
                .withVersion(eligibility.getVersion() + 1)
                .withEffectiveAt(rejectedAt);
        recordStatusChange(MemberStatus.WITHDRAWN, "Candidate rejected by Board");
        this.version++;
    }

    public void suspend(Instant suspendedAt) {
        if (status != MemberStatus.ACTIVE) {
            throw new IllegalStateException("Only ACTIVE members can be suspended");
        }
        this.status = MemberStatus.SUSPENDED;
        this.eligibility = Eligibility.suspended()
                .withVersion(eligibility.getVersion() + 1)
                .withEffectiveAt(suspendedAt);
        recordStatusChange(MemberStatus.SUSPENDED, "Member suspended by Board");
        this.version++;
    }

    public void reinstate(Instant reinstatedAt) {
        if (status != MemberStatus.SUSPENDED) {
            throw new IllegalStateException("Only SUSPENDED members can be reinstated");
        }
        this.status = MemberStatus.ACTIVE;
        this.eligibility =
                Eligibility.active().withVersion(eligibility.getVersion() + 1).withEffectiveAt(reinstatedAt);
        recordStatusChange(MemberStatus.ACTIVE, "Member reinstated by Board");
        this.version++;
    }

    public void exclude(AssemblyMinutes assemblyMinutes, Instant excludedAt) {
        if (status != MemberStatus.ACTIVE && status != MemberStatus.SUSPENDED) {
            throw new IllegalStateException("Only ACTIVE or SUSPENDED members can be excluded");
        }
        this.status = MemberStatus.EXCLUDED;
        this.eligibility =
                Eligibility.excluded().withVersion(eligibility.getVersion() + 1).withEffectiveAt(excludedAt);
        recordStatusChange(MemberStatus.EXCLUDED, "Member excluded by Assembly: " + assemblyMinutes.getNumber());
        this.version++;
    }

    public void withdraw(Instant withdrawnAt) {
        if (status != MemberStatus.ACTIVE && status != MemberStatus.SUSPENDED) {
            throw new IllegalStateException("Only ACTIVE or SUSPENDED members can withdraw");
        }
        this.status = MemberStatus.WITHDRAWN;
        this.eligibility = Eligibility.withdrawn()
                .withVersion(eligibility.getVersion() + 1)
                .withEffectiveAt(withdrawnAt);
        recordStatusChange(MemberStatus.WITHDRAWN, "Member withdrew voluntarily");
        this.version++;
    }

    public void updateContactDetails(ContactDetails newDetails, Instant changedAt) {
        if (status == MemberStatus.EXCLUDED || status == MemberStatus.WITHDRAWN) {
            throw new IllegalStateException("Cannot update contact details for excluded or withdrawn members");
        }
        this.phoneEnc = newDetails.getPhone();
        this.emailEnc = newDetails.getEmail();
        this.addressEnc = newDetails.getAddress();
        this.contactChanges.add(new ContactChange(changedAt));
        this.version++;
    }

    public void addRestriction(Restriction restriction, Instant effectiveAt) {
        List<Restriction> newRestrictions = new ArrayList<>(eligibility.getRestrictions());
        if (!newRestrictions.contains(restriction)) {
            newRestrictions.add(restriction);
            this.eligibility = new Eligibility(
                    eligibility.getVersion() + 1,
                    calculateCanTransact(newRestrictions),
                    calculateCanApplyForCredit(newRestrictions),
                    calculateCanVote(newRestrictions),
                    newRestrictions,
                    effectiveAt);
            this.version++;
        }
    }

    public void removeRestriction(Restriction restriction, Instant effectiveAt) {
        List<Restriction> newRestrictions = new ArrayList<>(eligibility.getRestrictions());
        if (newRestrictions.remove(restriction)) {
            this.eligibility = new Eligibility(
                    eligibility.getVersion() + 1,
                    calculateCanTransact(newRestrictions),
                    calculateCanApplyForCredit(newRestrictions),
                    calculateCanVote(newRestrictions),
                    newRestrictions,
                    effectiveAt);
            this.version++;
        }
    }

    private boolean calculateCanTransact(List<Restriction> restrictions) {
        return restrictions.stream()
                .noneMatch(r -> r == Restriction.PENDING
                        || r == Restriction.SUSPENDED
                        || r == Restriction.EXCLUDED
                        || r == Restriction.WITHDRAWN
                        || r == Restriction.CONTRIBUTION_ARREARS
                        || r == Restriction.SETTLEMENT_IN_PROGRESS);
    }

    private boolean calculateCanApplyForCredit(List<Restriction> restrictions) {
        return restrictions.stream()
                .noneMatch(r -> r == Restriction.PENDING
                        || r == Restriction.SUSPENDED
                        || r == Restriction.EXCLUDED
                        || r == Restriction.WITHDRAWN
                        || r == Restriction.CONTRIBUTION_ARREARS
                        || r == Restriction.CREDIT_DELINQUENCY
                        || r == Restriction.SETTLEMENT_IN_PROGRESS);
    }

    private boolean calculateCanVote(List<Restriction> restrictions) {
        return restrictions.stream()
                .noneMatch(r -> r == Restriction.PENDING
                        || r == Restriction.SUSPENDED
                        || r == Restriction.EXCLUDED
                        || r == Restriction.WITHDRAWN);
    }

    private void recordStatusChange(MemberStatus newStatus, String reason) {
        this.statusChanges.add(new MemberStatusChange(newStatus, reason, Instant.now()));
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

    public MemberStatus getStatus() {
        return status;
    }

    public LocalDate getAdmissionDate() {
        return admissionDate;
    }

    public CertificateNumber getCertificateNumber() {
        return certificateNumber;
    }

    public Instant getRegisteredAt() {
        return registeredAt;
    }

    public Eligibility getEligibility() {
        return eligibility;
    }

    public String getFullNameEnc() {
        return fullNameEnc;
    }

    public String getIdentityNumberEnc() {
        return identityNumberEnc;
    }

    public String getIdentityNumberBidx() {
        return identityNumberBidx;
    }

    public String getPhoneEnc() {
        return phoneEnc;
    }

    public String getEmailEnc() {
        return emailEnc;
    }

    public String getAddressEnc() {
        return addressEnc;
    }

    public List<MemberStatusChange> getStatusChanges() {
        return Collections.unmodifiableList(statusChanges);
    }

    public List<ContactChange> getContactChanges() {
        return Collections.unmodifiableList(contactChanges);
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    // Package-private setters for repository reconstruction
    public void setStatus(MemberStatus status) {
        this.status = status;
    }

    public void setAdmissionDate(LocalDate admissionDate) {
        this.admissionDate = admissionDate;
    }

    public void setCertificateNumber(CertificateNumber certificateNumber) {
        this.certificateNumber = certificateNumber;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Member member = (Member) o;
        return Objects.equals(memberId, member.memberId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(memberId);
    }
}

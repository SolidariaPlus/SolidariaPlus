package com.solidariaplus.membership.membermanagement.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class MemberTest {

    private static final String FULL_NAME_ENC = "encrypted-full-name";
    private static final String IDENTITY_NUMBER_ENC = "encrypted-identity-number";
    private static final String IDENTITY_NUMBER_BIDX = "blind-index-value";
    private static final String PHONE_ENC = "encrypted-phone";
    private static final String EMAIL_ENC = "encrypted-email";
    private static final String ADDRESS_ENC = "encrypted-address";
    private static final Instant NOW = Instant.now();

    @Test
    void shouldRegisterCandidateWithPendingStatus() {
        MemberId memberId = MemberId.random();
        MemberNumber memberNumber = MemberNumber.of("000123");
        BondType bondType = BondType.SAME_GUILD_OR_INSTITUTION;

        Member member = Member.registerCandidate(
                memberId,
                memberNumber,
                bondType,
                FULL_NAME_ENC,
                IDENTITY_NUMBER_ENC,
                IDENTITY_NUMBER_BIDX,
                PHONE_ENC,
                EMAIL_ENC,
                ADDRESS_ENC,
                NOW);

        assertThat(member.getMemberId()).isEqualTo(memberId);
        assertThat(member.getMemberNumber()).isEqualTo(memberNumber);
        assertThat(member.getBondType()).isEqualTo(bondType);
        assertThat(member.getStatus()).isEqualTo(MemberStatus.PENDING);
        assertThat(member.getRegisteredAt()).isEqualTo(NOW);
        assertThat(member.getEligibility().getRestrictions()).containsExactly(Restriction.PENDING);
        assertThat(member.getEligibility().isCanTransact()).isFalse();
        assertThat(member.getEligibility().isCanApplyForCredit()).isFalse();
        assertThat(member.getEligibility().isCanVote()).isFalse();
        assertThat(member.getStatusChanges()).hasSize(1);
        assertThat(member.getStatusChanges().get(0).getStatus()).isEqualTo(MemberStatus.PENDING);
    }

    @Test
    void shouldAdmitPendingMember() {
        Member member = createPendingMember();
        CertificateNumber certificateNumber = CertificateNumber.of(123);
        LocalDate admissionDate = LocalDate.now();
        Instant admittedAt = Instant.now();

        member.admit(certificateNumber, admissionDate, admittedAt);

        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(member.getCertificateNumber()).isEqualTo(certificateNumber);
        assertThat(member.getAdmissionDate()).isEqualTo(admissionDate);
        assertThat(member.getEligibility().getRestrictions()).isEmpty();
        assertThat(member.getEligibility().isCanTransact()).isTrue();
        assertThat(member.getEligibility().isCanApplyForCredit()).isTrue();
        assertThat(member.getEligibility().isCanVote()).isTrue();
        assertThat(member.getStatusChanges()).hasSize(2);
        assertThat(member.getStatusChanges().get(1).getStatus()).isEqualTo(MemberStatus.ACTIVE);
    }

    @Test
    void shouldRejectPendingCandidate() {
        Member member = createPendingMember();
        Instant rejectedAt = Instant.now();

        member.reject(rejectedAt);

        assertThat(member.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(member.getEligibility().getRestrictions()).containsExactly(Restriction.WITHDRAWN);
        assertThat(member.getEligibility().isCanTransact()).isFalse();
        assertThat(member.getEligibility().isCanApplyForCredit()).isFalse();
        assertThat(member.getEligibility().isCanVote()).isFalse();
        assertThat(member.getStatusChanges()).hasSize(2);
        assertThat(member.getStatusChanges().get(1).getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
    }

    @Test
    void shouldSuspendActiveMember() {
        Member member = createActiveMember();
        Instant suspendedAt = Instant.now();

        member.suspend(suspendedAt);

        assertThat(member.getStatus()).isEqualTo(MemberStatus.SUSPENDED);
        assertThat(member.getEligibility().getRestrictions()).containsExactly(Restriction.SUSPENDED);
        assertThat(member.getEligibility().isCanTransact()).isFalse();
        assertThat(member.getEligibility().isCanApplyForCredit()).isFalse();
        assertThat(member.getEligibility().isCanVote()).isFalse();
        assertThat(member.getStatusChanges()).hasSize(3);
        assertThat(member.getStatusChanges().get(2).getStatus()).isEqualTo(MemberStatus.SUSPENDED);
    }

    @Test
    void shouldReinstateSuspendedMember() {
        Member member = createSuspendedMember();
        Instant reinstatedAt = Instant.now();

        member.reinstate(reinstatedAt);

        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(member.getEligibility().getRestrictions()).isEmpty();
        assertThat(member.getEligibility().isCanTransact()).isTrue();
        assertThat(member.getEligibility().isCanApplyForCredit()).isTrue();
        assertThat(member.getEligibility().isCanVote()).isTrue();
        assertThat(member.getStatusChanges()).hasSize(4);
        assertThat(member.getStatusChanges().get(3).getStatus()).isEqualTo(MemberStatus.ACTIVE);
    }

    @Test
    void shouldExcludeActiveMemberWithAssemblyMinutes() {
        Member member = createActiveMember();
        AssemblyMinutes assemblyMinutes = new AssemblyMinutes("AG-2026-07", LocalDate.now());
        Instant excludedAt = Instant.now();

        member.exclude(assemblyMinutes, excludedAt);

        assertThat(member.getStatus()).isEqualTo(MemberStatus.EXCLUDED);
        assertThat(member.getEligibility().getRestrictions()).containsExactly(Restriction.EXCLUDED);
        assertThat(member.getEligibility().isCanTransact()).isFalse();
        assertThat(member.getEligibility().isCanApplyForCredit()).isFalse();
        assertThat(member.getEligibility().isCanVote()).isFalse();
    }

    @Test
    void shouldExcludeSuspendedMemberWithAssemblyMinutes() {
        Member member = createSuspendedMember();
        AssemblyMinutes assemblyMinutes = new AssemblyMinutes("AG-2026-07", LocalDate.now());
        Instant excludedAt = Instant.now();

        member.exclude(assemblyMinutes, excludedAt);

        assertThat(member.getStatus()).isEqualTo(MemberStatus.EXCLUDED);
    }

    @Test
    void shouldWithdrawActiveMember() {
        Member member = createActiveMember();
        Instant withdrawnAt = Instant.now();

        member.withdraw(withdrawnAt);

        assertThat(member.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(member.getEligibility().getRestrictions()).containsExactly(Restriction.WITHDRAWN);
    }

    @Test
    void shouldWithdrawSuspendedMember() {
        Member member = createSuspendedMember();
        Instant withdrawnAt = Instant.now();

        member.withdraw(withdrawnAt);

        assertThat(member.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
    }

    @Test
    void shouldUpdateContactDetailsForActiveMember() {
        Member member = createActiveMember();
        ContactDetails newDetails = new ContactDetails("new-phone", "new-email", "new-address");
        Instant changedAt = Instant.now();

        member.updateContactDetails(newDetails, changedAt);

        assertThat(member.getPhoneEnc()).isEqualTo("new-phone");
        assertThat(member.getEmailEnc()).isEqualTo("new-email");
        assertThat(member.getAddressEnc()).isEqualTo("new-address");
        assertThat(member.getContactChanges()).hasSize(1);
    }

    @Test
    void shouldThrowWhenAdmittingNonPendingMember() {
        Member member = createActiveMember();
        CertificateNumber certificateNumber = CertificateNumber.of(123);
        LocalDate admissionDate = LocalDate.now();
        Instant admittedAt = Instant.now();

        assertThatThrownBy(() -> member.admit(certificateNumber, admissionDate, admittedAt))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Only PENDING members can be admitted");
    }

    @Test
    void shouldThrowWhenRejectingNonPendingMember() {
        Member member = createActiveMember();
        Instant rejectedAt = Instant.now();

        assertThatThrownBy(() -> member.reject(rejectedAt))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Only PENDING candidates can be rejected");
    }

    @Test
    void shouldThrowWhenSuspendingNonActiveMember() {
        Member member = createPendingMember();
        Instant suspendedAt = Instant.now();

        assertThatThrownBy(() -> member.suspend(suspendedAt))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Only ACTIVE members can be suspended");
    }

    @Test
    void shouldThrowWhenReinstatingNonSuspendedMember() {
        Member member = createActiveMember();
        Instant reinstatedAt = Instant.now();

        assertThatThrownBy(() -> member.reinstate(reinstatedAt))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Only SUSPENDED members can be reinstated");
    }

    @Test
    void shouldThrowWhenExcludingPendingMember() {
        Member member = createPendingMember();
        AssemblyMinutes assemblyMinutes = new AssemblyMinutes("AG-2026-07", LocalDate.now());
        Instant excludedAt = Instant.now();

        assertThatThrownBy(() -> member.exclude(assemblyMinutes, excludedAt))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Only ACTIVE or SUSPENDED members can be excluded");
    }

    @Test
    void shouldThrowWhenExcludingWithdrawnMember() {
        Member member = createWithdrawnMember();
        AssemblyMinutes assemblyMinutes = new AssemblyMinutes("AG-2026-07", LocalDate.now());
        Instant excludedAt = Instant.now();

        assertThatThrownBy(() -> member.exclude(assemblyMinutes, excludedAt))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Only ACTIVE or SUSPENDED members can be excluded");
    }

    @Test
    void shouldThrowWhenWithdrawingPendingMember() {
        Member member = createPendingMember();
        Instant withdrawnAt = Instant.now();

        assertThatThrownBy(() -> member.withdraw(withdrawnAt))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Only ACTIVE or SUSPENDED members can withdraw");
    }

    @Test
    void shouldThrowWhenWithdrawingExcludedMember() {
        Member member = createExcludedMember();
        Instant withdrawnAt = Instant.now();

        assertThatThrownBy(() -> member.withdraw(withdrawnAt))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Only ACTIVE or SUSPENDED members can withdraw");
    }

    @Test
    void shouldThrowWhenUpdatingContactDetailsForExcludedMember() {
        Member member = createExcludedMember();
        ContactDetails newDetails = new ContactDetails("new-phone", "new-email", "new-address");
        Instant changedAt = Instant.now();

        assertThatThrownBy(() -> member.updateContactDetails(newDetails, changedAt))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Cannot update contact details for excluded or withdrawn members");
    }

    @Test
    void shouldThrowWhenUpdatingContactDetailsForWithdrawnMember() {
        Member member = createWithdrawnMember();
        ContactDetails newDetails = new ContactDetails("new-phone", "new-email", "new-address");
        Instant changedAt = Instant.now();

        assertThatThrownBy(() -> member.updateContactDetails(newDetails, changedAt))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Cannot update contact details for excluded or withdrawn members");
    }

    @Test
    void shouldAddRestriction() {
        Member member = createActiveMember();
        Instant effectiveAt = Instant.now();

        member.addRestriction(Restriction.CONTRIBUTION_ARREARS, effectiveAt);

        assertThat(member.getEligibility().getRestrictions()).contains(Restriction.CONTRIBUTION_ARREARS);
        assertThat(member.getEligibility().isCanTransact()).isFalse();
        assertThat(member.getEligibility().isCanApplyForCredit()).isFalse();
        assertThat(member.getEligibility().isCanVote()).isTrue();
    }

    @Test
    void shouldNotAddDuplicateRestriction() {
        Member member = createActiveMember();
        Instant effectiveAt = Instant.now();

        member.addRestriction(Restriction.CONTRIBUTION_ARREARS, effectiveAt);
        int versionBefore = member.getEligibility().getVersion();
        member.addRestriction(Restriction.CONTRIBUTION_ARREARS, effectiveAt);

        assertThat(member.getEligibility().getVersion()).isEqualTo(versionBefore);
    }

    @Test
    void shouldRemoveRestriction() {
        Member member = createActiveMember();
        Instant effectiveAt = Instant.now();
        member.addRestriction(Restriction.CONTRIBUTION_ARREARS, effectiveAt);

        member.removeRestriction(Restriction.CONTRIBUTION_ARREARS, effectiveAt);

        assertThat(member.getEligibility().getRestrictions()).doesNotContain(Restriction.CONTRIBUTION_ARREARS);
        assertThat(member.getEligibility().isCanTransact()).isTrue();
        assertThat(member.getEligibility().isCanApplyForCredit()).isTrue();
        assertThat(member.getEligibility().isCanVote()).isTrue();
    }

    @Test
    void shouldNotRemoveNonExistentRestriction() {
        Member member = createActiveMember();
        int versionBefore = member.getEligibility().getVersion();
        member.removeRestriction(Restriction.CONTRIBUTION_ARREARS, Instant.now());

        assertThat(member.getEligibility().getVersion()).isEqualTo(versionBefore);
    }

    @Test
    void shouldCalculateEligibilityForActiveWithArrears() {
        Member member = createActiveMember();
        member.addRestriction(Restriction.CONTRIBUTION_ARREARS, Instant.now());

        assertThat(member.getEligibility().isCanTransact()).isFalse();
        assertThat(member.getEligibility().isCanApplyForCredit()).isFalse();
        assertThat(member.getEligibility().isCanVote()).isTrue();
    }

    @Test
    void shouldCalculateEligibilityForActiveWithCreditDelinquency() {
        Member member = createActiveMember();
        member.addRestriction(Restriction.CREDIT_DELINQUENCY, Instant.now());

        assertThat(member.getEligibility().isCanTransact()).isTrue();
        assertThat(member.getEligibility().isCanApplyForCredit()).isFalse();
        assertThat(member.getEligibility().isCanVote()).isTrue();
    }

    @Test
    void shouldCalculateEligibilityForActiveWithSettlementInProgress() {
        Member member = createActiveMember();
        member.addRestriction(Restriction.SETTLEMENT_IN_PROGRESS, Instant.now());

        assertThat(member.getEligibility().isCanTransact()).isFalse();
        assertThat(member.getEligibility().isCanApplyForCredit()).isFalse();
        assertThat(member.getEligibility().isCanVote()).isTrue();
    }

    private Member createPendingMember() {
        return Member.registerCandidate(
                MemberId.random(),
                MemberNumber.of("000123"),
                BondType.SAME_GUILD_OR_INSTITUTION,
                FULL_NAME_ENC,
                IDENTITY_NUMBER_ENC,
                IDENTITY_NUMBER_BIDX,
                PHONE_ENC,
                EMAIL_ENC,
                ADDRESS_ENC,
                NOW);
    }

    private Member createActiveMember() {
        Member member = createPendingMember();
        member.admit(CertificateNumber.of(123), LocalDate.now(), Instant.now());
        return member;
    }

    private Member createSuspendedMember() {
        Member member = createActiveMember();
        member.suspend(Instant.now());
        return member;
    }

    private Member createExcludedMember() {
        Member member = createActiveMember();
        member.exclude(new AssemblyMinutes("AG-2026-07", LocalDate.now()), Instant.now());
        return member;
    }

    private Member createWithdrawnMember() {
        Member member = createActiveMember();
        member.withdraw(Instant.now());
        return member;
    }
}

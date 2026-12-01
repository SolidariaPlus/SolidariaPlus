package com.solidariaplus.membership.membermanagement.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.model.AssemblyMinutes;
import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatusChange;
import com.solidariaplus.membership.membermanagement.domain.model.PersonalData;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class MemberTest {
    private static final Instant NOW = Instant.parse("2026-11-30T12:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-11-30");
    private static final AssemblyMinutes MINUTES = new AssemblyMinutes("AG-1", TODAY);

    private static Member candidate() {
        PersonalData data = new PersonalData("name", "id", "bidx", "phone", "email", "address");
        return Member.register(Uuids.v7(), "000001", BondType.FAMILY_GROUP, data, NOW);
    }

    private static Member activeMember() {
        Member member = candidate();
        member.certifyBond(NOW);
        member.admit(1, TODAY, NOW);
        return member;
    }

    private static void assertRejected(Runnable operation, ErrorCode code) {
        assertThatThrownBy(operation::run)
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.code()).isEqualTo(code));
    }

    @Test
    void registersAPendingCandidateWithoutRights() {
        Member member = candidate();

        assertThat(member.status()).isEqualTo(MemberStatus.PENDING);
        assertThat(member.eligibility().version()).isEqualTo(1);
        assertThat(member.eligibility().restrictions()).containsExactly(Restriction.PENDING);
        assertThat(member.eligibility().canTransact()).isFalse();
        assertThat(member.drainStatusChanges())
                .extracting(MemberStatusChange::status)
                .containsExactly(MemberStatus.PENDING);
        assertThat(member.drainStatusChanges()).isEmpty();
    }

    @Test
    void admitsOnlyACertifiedCandidate() {
        Member member = candidate();

        assertRejected(() -> member.admit(1, TODAY, NOW), ErrorCode.BOND_NOT_CERTIFIED);

        member.certifyBond(NOW);
        member.admit(7, TODAY, NOW);

        assertThat(member.status()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(member.certificateNumber()).isEqualTo(7);
        assertThat(member.admissionDate()).isEqualTo(TODAY);
        assertThat(member.eligibility().version()).isEqualTo(2);
        assertThat(member.eligibility().restrictions()).isEmpty();
        assertThat(member.eligibility().canApplyForCredit()).isTrue();
    }

    @Test
    void suspendsReinstatesAndExcludes() {
        Member member = activeMember();

        member.suspend(NOW);
        assertThat(member.eligibility().restrictions()).containsExactly(Restriction.SUSPENDED);

        member.reinstate(NOW);
        assertThat(member.status()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(member.eligibility().canVote()).isTrue();

        member.exclude(MINUTES, NOW);
        assertThat(member.status()).isEqualTo(MemberStatus.EXCLUDED);
        assertThat(member.eligibility().version()).isEqualTo(5);
    }

    @Test
    void rejectsACandidate() {
        Member member = candidate();

        member.reject("Common bond not proven", NOW);

        assertThat(member.status()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(member.eligibility().restrictions()).containsExactly(Restriction.WITHDRAWN);
    }

    @Test
    void refusesInvalidTransitions() {
        assertRejected(() -> candidate().suspend(NOW), ErrorCode.MEMBER_NOT_ELIGIBLE);
        assertRejected(() -> candidate().exclude(MINUTES, NOW), ErrorCode.MEMBER_NOT_ELIGIBLE);
        assertRejected(() -> activeMember().reinstate(NOW), ErrorCode.MEMBER_NOT_ELIGIBLE);
        assertRejected(() -> activeMember().reject("late", NOW), ErrorCode.MEMBER_NOT_ELIGIBLE);
        assertRejected(() -> activeMember().certifyBond(NOW), ErrorCode.MEMBER_NOT_ELIGIBLE);
    }

    @Test
    void keepsReportedRestrictionsAcrossTransitions() {
        Member member = activeMember();

        assertThat(member.addRestriction(Restriction.CONTRIBUTION_ARREARS, NOW)).isTrue();
        assertThat(member.addRestriction(Restriction.CONTRIBUTION_ARREARS, NOW)).isFalse();
        member.suspend(NOW);
        member.reinstate(NOW);

        assertThat(member.eligibility().restrictions()).containsExactly(Restriction.CONTRIBUTION_ARREARS);
        assertThat(member.eligibility().canApplyForCredit()).isFalse();
        assertThat(member.eligibility().canVote()).isFalse();
        assertThat(member.removeRestriction(Restriction.CONTRIBUTION_ARREARS, NOW))
                .isTrue();
        assertThat(member.eligibility().canApplyForCredit()).isTrue();
        assertThat(member.eligibility().canVote()).isTrue();
    }

    @Test
    void updatesOnlyTheGivenContactValues() {
        Member member = activeMember();

        member.updateContact("new-phone", null, null, NOW);

        assertThat(member.state().personalData().phoneEnc()).isEqualTo("new-phone");
        assertThat(member.state().personalData().emailEnc()).isEqualTo("email");
        assertThat(member.drainContactChanges()).containsExactly(NOW);
    }

    @Test
    void refusesContactChangesAfterTheMembershipEnded() {
        Member member = activeMember();
        member.exclude(MINUTES, NOW);

        assertRejected(() -> member.updateContact("phone", null, null, NOW), ErrorCode.MEMBER_NOT_ELIGIBLE);
    }

    @Test
    void generatesVersion7Identifiers() {
        assertThat(Uuids.v7().version()).isEqualTo(7);
        assertThat(Uuids.v7().variant()).isEqualTo(2);
    }
}

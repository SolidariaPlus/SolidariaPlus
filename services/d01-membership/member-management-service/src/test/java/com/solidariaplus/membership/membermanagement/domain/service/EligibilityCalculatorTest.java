package com.solidariaplus.membership.membermanagement.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.CertificateNumber;
import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.MemberNumber;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class EligibilityCalculatorTest {

    @Test
    void shouldCalculateEligibilityForPending() {
        Instant now = Instant.now();
        Eligibility eligibility = EligibilityCalculator.calculateFromStatus(MemberStatus.PENDING, now);

        assertThat(eligibility.isCanTransact()).isFalse();
        assertThat(eligibility.isCanApplyForCredit()).isFalse();
        assertThat(eligibility.isCanVote()).isFalse();
        assertThat(eligibility.getRestrictions()).containsExactly(Restriction.PENDING);
    }

    @Test
    void shouldCalculateEligibilityForActive() {
        Instant now = Instant.now();
        Eligibility eligibility = EligibilityCalculator.calculateFromStatus(MemberStatus.ACTIVE, now);

        assertThat(eligibility.isCanTransact()).isTrue();
        assertThat(eligibility.isCanApplyForCredit()).isTrue();
        assertThat(eligibility.isCanVote()).isTrue();
        assertThat(eligibility.getRestrictions()).isEmpty();
    }

    @Test
    void shouldCalculateEligibilityForSuspended() {
        Instant now = Instant.now();
        Eligibility eligibility = EligibilityCalculator.calculateFromStatus(MemberStatus.SUSPENDED, now);

        assertThat(eligibility.isCanTransact()).isFalse();
        assertThat(eligibility.isCanApplyForCredit()).isFalse();
        assertThat(eligibility.isCanVote()).isFalse();
        assertThat(eligibility.getRestrictions()).containsExactly(Restriction.SUSPENDED);
    }

    @Test
    void shouldCalculateEligibilityForExcluded() {
        Instant now = Instant.now();
        Eligibility eligibility = EligibilityCalculator.calculateFromStatus(MemberStatus.EXCLUDED, now);

        assertThat(eligibility.isCanTransact()).isFalse();
        assertThat(eligibility.isCanApplyForCredit()).isFalse();
        assertThat(eligibility.isCanVote()).isFalse();
        assertThat(eligibility.getRestrictions()).containsExactly(Restriction.EXCLUDED);
    }

    @Test
    void shouldCalculateEligibilityForWithdrawn() {
        Instant now = Instant.now();
        Eligibility eligibility = EligibilityCalculator.calculateFromStatus(MemberStatus.WITHDRAWN, now);

        assertThat(eligibility.isCanTransact()).isFalse();
        assertThat(eligibility.isCanApplyForCredit()).isFalse();
        assertThat(eligibility.isCanVote()).isFalse();
        assertThat(eligibility.getRestrictions()).containsExactly(Restriction.WITHDRAWN);
    }

    @Test
    void shouldCalculateWithAdditionalRestrictions() {
        Instant now = Instant.now();
        Eligibility eligibility = EligibilityCalculator.calculateWithRestrictions(
                MemberStatus.ACTIVE, List.of(Restriction.CONTRIBUTION_ARREARS), now);

        assertThat(eligibility.isCanTransact()).isFalse();
        assertThat(eligibility.isCanApplyForCredit()).isFalse();
        assertThat(eligibility.isCanVote()).isTrue();
        assertThat(eligibility.getRestrictions()).contains(Restriction.CONTRIBUTION_ARREARS);
    }

    @Test
    void shouldCalculateWithMultipleRestrictions() {
        Instant now = Instant.now();
        Eligibility eligibility = EligibilityCalculator.calculateWithRestrictions(
                MemberStatus.ACTIVE, List.of(Restriction.CONTRIBUTION_ARREARS, Restriction.CREDIT_DELINQUENCY), now);

        assertThat(eligibility.isCanTransact()).isFalse();
        assertThat(eligibility.isCanApplyForCredit()).isFalse();
        assertThat(eligibility.isCanVote()).isTrue();
    }

    @Test
    void shouldRecalculateForMemberWithArrears() {
        Member member = createActiveMember();
        member.addRestriction(Restriction.CONTRIBUTION_ARREARS, Instant.now());

        Eligibility recalculated = EligibilityCalculator.recalculate(member, Instant.now());

        assertThat(recalculated.isCanTransact()).isFalse();
        assertThat(recalculated.isCanApplyForCredit()).isFalse();
        assertThat(recalculated.isCanVote()).isTrue();
        assertThat(recalculated.getVersion()).isEqualTo(member.getEligibility().getVersion() + 1);
    }

    private Member createActiveMember() {
        Member member = Member.registerCandidate(
                MemberId.random(),
                MemberNumber.of("000123"),
                BondType.SAME_GUILD_OR_INSTITUTION,
                "enc",
                "enc",
                "bidx",
                "enc",
                "enc",
                "enc",
                Instant.now());
        member.admit(CertificateNumber.of(123), LocalDate.now(), Instant.now());
        return member;
    }
}

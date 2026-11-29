package com.solidariaplus.membership.membermanagement.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.membership.membermanagement.domain.error.InvalidStateTransitionException;
import com.solidariaplus.membership.membermanagement.domain.model.AssemblyMinutes;
import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.CertificateNumber;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.MemberNumber;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class MemberDomainServiceTest {

    @Test
    void shouldAllowValidTransitions() {
        assertThat(MemberDomainService.isValidTransition(MemberStatus.PENDING, MemberStatus.ACTIVE))
                .isTrue();
        assertThat(MemberDomainService.isValidTransition(MemberStatus.PENDING, MemberStatus.WITHDRAWN))
                .isTrue();
        assertThat(MemberDomainService.isValidTransition(MemberStatus.ACTIVE, MemberStatus.SUSPENDED))
                .isTrue();
        assertThat(MemberDomainService.isValidTransition(MemberStatus.ACTIVE, MemberStatus.EXCLUDED))
                .isTrue();
        assertThat(MemberDomainService.isValidTransition(MemberStatus.ACTIVE, MemberStatus.WITHDRAWN))
                .isTrue();
        assertThat(MemberDomainService.isValidTransition(MemberStatus.SUSPENDED, MemberStatus.ACTIVE))
                .isTrue();
        assertThat(MemberDomainService.isValidTransition(MemberStatus.SUSPENDED, MemberStatus.EXCLUDED))
                .isTrue();
        assertThat(MemberDomainService.isValidTransition(MemberStatus.SUSPENDED, MemberStatus.WITHDRAWN))
                .isTrue();
    }

    @Test
    void shouldRejectInvalidTransitions() {
        assertThat(MemberDomainService.isValidTransition(MemberStatus.PENDING, MemberStatus.SUSPENDED))
                .isFalse();
        assertThat(MemberDomainService.isValidTransition(MemberStatus.PENDING, MemberStatus.EXCLUDED))
                .isFalse();
        assertThat(MemberDomainService.isValidTransition(MemberStatus.ACTIVE, MemberStatus.PENDING))
                .isFalse();
        assertThat(MemberDomainService.isValidTransition(MemberStatus.SUSPENDED, MemberStatus.PENDING))
                .isFalse();
        assertThat(MemberDomainService.isValidTransition(MemberStatus.EXCLUDED, MemberStatus.ACTIVE))
                .isFalse();
        assertThat(MemberDomainService.isValidTransition(MemberStatus.EXCLUDED, MemberStatus.SUSPENDED))
                .isFalse();
        assertThat(MemberDomainService.isValidTransition(MemberStatus.EXCLUDED, MemberStatus.PENDING))
                .isFalse();
        assertThat(MemberDomainService.isValidTransition(MemberStatus.WITHDRAWN, MemberStatus.ACTIVE))
                .isFalse();
        assertThat(MemberDomainService.isValidTransition(MemberStatus.WITHDRAWN, MemberStatus.SUSPENDED))
                .isFalse();
        assertThat(MemberDomainService.isValidTransition(MemberStatus.WITHDRAWN, MemberStatus.PENDING))
                .isFalse();
    }

    @Test
    void shouldValidateCanAdmit() {
        Member pending = createPendingMember();
        MemberDomainService.validateCanAdmit(pending);

        Member active = createActiveMember();
        assertThatThrownBy(() -> MemberDomainService.validateCanAdmit(active))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("ACTIVE");
    }

    @Test
    void shouldValidateCanReject() {
        Member pending = createPendingMember();
        MemberDomainService.validateCanReject(pending);

        Member active = createActiveMember();
        assertThatThrownBy(() -> MemberDomainService.validateCanReject(active))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("ACTIVE");
    }

    @Test
    void shouldValidateCanSuspend() {
        Member active = createActiveMember();
        MemberDomainService.validateCanSuspend(active);

        Member pending = createPendingMember();
        assertThatThrownBy(() -> MemberDomainService.validateCanSuspend(pending))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("PENDING");
    }

    @Test
    void shouldValidateCanReinstate() {
        Member suspended = createSuspendedMember();
        MemberDomainService.validateCanReinstate(suspended);

        Member active = createActiveMember();
        assertThatThrownBy(() -> MemberDomainService.validateCanReinstate(active))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("ACTIVE");
    }

    @Test
    void shouldValidateCanExclude() {
        Member active = createActiveMember();
        MemberDomainService.validateCanExclude(active);

        Member suspended = createSuspendedMember();
        MemberDomainService.validateCanExclude(suspended);

        Member pending = createPendingMember();
        assertThatThrownBy(() -> MemberDomainService.validateCanExclude(pending))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("PENDING");
    }

    @Test
    void shouldValidateCanWithdraw() {
        Member active = createActiveMember();
        MemberDomainService.validateCanWithdraw(active);

        Member suspended = createSuspendedMember();
        MemberDomainService.validateCanWithdraw(suspended);

        Member pending = createPendingMember();
        assertThatThrownBy(() -> MemberDomainService.validateCanWithdraw(pending))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("PENDING");
    }

    @Test
    void shouldValidateCanUpdateContactDetails() {
        Member active = createActiveMember();
        MemberDomainService.validateCanUpdateContactDetails(active);

        Member suspended = createSuspendedMember();
        MemberDomainService.validateCanUpdateContactDetails(suspended);

        Member excluded = createExcludedMember();
        assertThatThrownBy(() -> MemberDomainService.validateCanUpdateContactDetails(excluded))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("EXCLUDED");

        Member withdrawn = createWithdrawnMember();
        assertThatThrownBy(() -> MemberDomainService.validateCanUpdateContactDetails(withdrawn))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("WITHDRAWN");
    }

    private Member createPendingMember() {
        return Member.registerCandidate(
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

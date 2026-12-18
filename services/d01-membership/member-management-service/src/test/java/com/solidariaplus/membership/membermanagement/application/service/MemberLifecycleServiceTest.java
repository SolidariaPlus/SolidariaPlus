package com.solidariaplus.membership.membermanagement.application.service;

import static com.solidariaplus.membership.membermanagement.application.service.Members.CLOCK;
import static com.solidariaplus.membership.membermanagement.application.service.Members.NOW;
import static com.solidariaplus.membership.membermanagement.application.service.Members.TODAY;
import static com.solidariaplus.membership.membermanagement.application.service.Members.assertRejected;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.event.MemberAdmitted;
import com.solidariaplus.membership.membermanagement.domain.event.MemberSuspended;
import com.solidariaplus.membership.membermanagement.domain.event.MembershipEnded;
import com.solidariaplus.membership.membermanagement.domain.model.AssemblyMinutes;
import com.solidariaplus.membership.membermanagement.domain.model.EndType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class MemberLifecycleServiceTest {
    private final MemberChanges changes = mock(MemberChanges.class);
    private final EventPublisherPort events = mock(EventPublisherPort.class);
    private final AuditTrail audit = mock(AuditTrail.class);
    private final MemberLifecycleService service = new MemberLifecycleService(changes, events, audit, CLOCK);

    private Member loaded(Member member) {
        when(changes.load(member.memberId())).thenReturn(member);
        return member;
    }

    @Test
    void admittingPublishesTheAdmissionAndRecordsIt() {
        Member member = Members.candidate();
        member.certifyBond(NOW);
        loaded(member);

        service.admit(member.memberId(), 12, TODAY);

        assertThat(member.status()).isEqualTo(MemberStatus.ACTIVE);
        verify(events).publish(new MemberAdmitted(member.memberId(), "000007", 12, TODAY, NOW));
        verify(audit).member("MEMBER_ADMITTED", member.memberId());
        verify(changes).saveWithEligibility(member);
    }

    @Test
    void aCandidateWithoutCertifiedBondIsNotAdmittedAndNothingIsWritten() {
        Member member = loaded(Members.candidate());

        assertRejected(() -> service.admit(member.memberId(), 12, TODAY), ErrorCode.BOND_NOT_CERTIFIED);

        verify(events, never()).publish(any());
        verify(changes, never()).saveWithEligibility(any());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void rejectingNeedsAReason(String reason) {
        assertRejected(() -> service.reject(Members.candidate().memberId(), reason), ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void aReasonLongerThanFiveHundredCharactersIsRejected() {
        String reason = "x".repeat(501);

        assertRejected(() -> service.reject(Members.candidate().memberId(), reason), ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void rejectingEndsTheCandidacyWithoutAnEvent() {
        Member member = loaded(Members.candidate());

        service.reject(member.memberId(), "Evidence missing");

        assertThat(member.status()).isEqualTo(MemberStatus.WITHDRAWN);
        verify(events, never()).publish(any());
        verify(audit).member("MEMBER_REJECTED", member.memberId());
    }

    @Test
    void suspendingAndReinstatingChangeTheStatus() {
        Member member = loaded(Members.active());

        service.suspend(member.memberId());
        assertThat(member.status()).isEqualTo(MemberStatus.SUSPENDED);
        verify(events).publish(new MemberSuspended(member.memberId(), NOW));

        service.reinstate(member.memberId());
        assertThat(member.status()).isEqualTo(MemberStatus.ACTIVE);
        verify(audit).member("MEMBER_REINSTATED", member.memberId());
    }

    @Test
    void excludingEndsTheMembershipWithTheMinutesOfTheAssembly() {
        Member member = loaded(Members.active());
        AssemblyMinutes minutes = new AssemblyMinutes("AG-7", TODAY);

        service.exclude(member.memberId(), minutes);

        assertThat(member.status()).isEqualTo(MemberStatus.EXCLUDED);
        verify(events).publish(new MembershipEnded(member.memberId(), EndType.EXCLUDED, minutes, NOW));
    }
}

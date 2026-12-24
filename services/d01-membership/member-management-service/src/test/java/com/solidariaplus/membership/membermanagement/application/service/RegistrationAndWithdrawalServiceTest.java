package com.solidariaplus.membership.membermanagement.application.service;

import static com.solidariaplus.membership.membermanagement.application.service.Members.CLOCK;
import static com.solidariaplus.membership.membermanagement.application.service.Members.NOW;
import static com.solidariaplus.membership.membermanagement.application.service.Members.assertRejected;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.event.MemberRegistered;
import com.solidariaplus.membership.membermanagement.domain.event.MembershipEnded;
import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.CounterName;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import com.solidariaplus.membership.membermanagement.domain.model.Settlement;
import com.solidariaplus.membership.membermanagement.domain.model.SettlementStatus;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import com.solidariaplus.membership.membermanagement.domain.port.output.CountersRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.EncryptionService;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.SettlementsRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RegistrationAndWithdrawalServiceTest {
    private static final String IDENTITY_NUMBER = "1710034065";

    private final MemberRepository members = mock(MemberRepository.class);
    private final CountersRepository counters = mock(CountersRepository.class);
    private final EventPublisherPort events = mock(EventPublisherPort.class);
    private final EncryptionService encryption = mock(EncryptionService.class);
    private final SettlementsRepository settlements = mock(SettlementsRepository.class);
    private final MemberChanges changes = mock(MemberChanges.class);
    private final AuditTrail audit = mock(AuditTrail.class);
    private final RegisterCandidateService registration =
            new RegisterCandidateService(members, counters, events, encryption, audit, CLOCK);
    private final WithdrawalService withdrawal = new WithdrawalService(changes, settlements, events, audit, CLOCK);

    private static RegisterCandidateService.Command command(String identityNumber) {
        return new RegisterCandidateService.Command(
                "Synthetic Person", identityNumber, "0990000000", "a@example.com", "Quito", BondType.COMMON_EMPLOYER);
    }

    @Test
    void anInvalidIdentityNumberIsRejectedBeforeAnythingIsRead() {
        assertRejected(() -> registration.register(command("1710034060")), ErrorCode.IDENTITY_NUMBER_INVALID);

        verify(members, never()).save(any());
    }

    @Test
    void aRegisteredIdentityNumberIsRejected() {
        when(encryption.blindIndex(IDENTITY_NUMBER)).thenReturn("bidx");
        when(members.existsByIdentityNumberBidx("bidx")).thenReturn(true);

        assertRejected(
                () -> registration.register(command(IDENTITY_NUMBER)), ErrorCode.IDENTITY_NUMBER_ALREADY_REGISTERED);

        verify(members, never()).save(any());
    }

    @Test
    void aCandidateIsStoredEncryptedPendingAndWithASequentialNumber() {
        when(encryption.blindIndex(IDENTITY_NUMBER)).thenReturn("bidx");
        when(encryption.encrypt(anyString())).thenAnswer(call -> "enc:" + call.getArgument(0));
        when(counters.nextValue(CounterName.MEMBER_NUMBER)).thenReturn(42L);

        Member member = registration.register(command(IDENTITY_NUMBER));

        assertThat(member.status()).isEqualTo(MemberStatus.PENDING);
        assertThat(member.memberNumber()).isEqualTo("000042");
        assertThat(member.state().personalData().identityNumberEnc()).isEqualTo("enc:" + IDENTITY_NUMBER);
        verify(members).save(member);
        verify(events).publish(isA(MemberRegistered.class));
        verify(audit).member("CANDIDATE_REGISTERED", member.memberId());
    }

    @Test
    void requestingAWithdrawalRestrictsTheMemberAndStoresTheSettlement() {
        Member member = Members.active();
        when(changes.load(member.memberId())).thenReturn(member);

        Settlement settlement = withdrawal.request(member.memberId(), 50_000, 20_000, UUID.randomUUID());

        assertThat(settlement.netCents()).isEqualTo(30_000);
        assertThat(member.eligibility().canTransact()).isFalse();
        verify(settlements).insert(settlement);
        verify(changes).saveWithEligibility(member);
    }

    @Test
    void obligationsAboveThePositionStopTheWithdrawal() {
        Member member = Members.active();
        when(changes.load(member.memberId())).thenReturn(member);

        assertRejected(
                () -> withdrawal.request(member.memberId(), 100, 101, UUID.randomUUID()),
                ErrorCode.SETTLEMENT_OBLIGATIONS_EXCEED_POSITION);

        verify(settlements, never()).insert(any());
    }

    @Test
    void anUnknownSettlementIsNotAuthorized() {
        when(settlements.findForUpdate(any())).thenReturn(Optional.empty());

        assertRejected(() -> withdrawal.authorize(Uuids.v7(), UUID.randomUUID()), ErrorCode.NOT_FOUND);
    }

    @Test
    void whoRequestedTheWithdrawalMayNotAuthorizeIt() {
        UUID requester = UUID.randomUUID();
        Settlement pending = Settlement.request(Uuids.v7(), 100, 0, requester, NOW);
        when(settlements.findForUpdate(pending.settlementId())).thenReturn(Optional.of(pending));

        assertRejected(
                () -> withdrawal.authorize(pending.settlementId(), requester), ErrorCode.SAME_PERSON_NOT_ALLOWED);

        verify(events, never()).publish(any());
    }

    @Test
    void aSecondBoardMemberCompletesTheWithdrawal() {
        Member member = Members.active();
        member.startSettlement(NOW);
        Settlement pending = Settlement.request(member.memberId(), 900, 100, UUID.randomUUID(), NOW);
        when(settlements.findForUpdate(pending.settlementId())).thenReturn(Optional.of(pending));
        when(changes.load(member.memberId())).thenReturn(member);

        Settlement done = withdrawal.authorize(pending.settlementId(), UUID.randomUUID());

        assertThat(done.status()).isEqualTo(SettlementStatus.COMPLETED);
        assertThat(member.status()).isEqualTo(MemberStatus.WITHDRAWN);
        verify(settlements).updateAuthorization(done);
        verify(events).publish(isA(MembershipEnded.class));
        verify(audit).settlement("MEMBER_WITHDREW", member.memberId(), 800);
    }
}

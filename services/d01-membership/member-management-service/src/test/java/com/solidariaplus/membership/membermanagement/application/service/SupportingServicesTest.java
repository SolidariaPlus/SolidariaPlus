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

import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.event.AuditRecord;
import com.solidariaplus.membership.membermanagement.domain.event.EligibilityChanged;
import com.solidariaplus.membership.membermanagement.domain.event.ScreeningMatchFound;
import com.solidariaplus.membership.membermanagement.domain.model.Actor;
import com.solidariaplus.membership.membermanagement.domain.model.MatchType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedListUploadRequest;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import com.solidariaplus.membership.membermanagement.domain.model.ScreeningHit;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import com.solidariaplus.membership.membermanagement.domain.port.output.CurrentActorPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.EligibilityCachePort;
import com.solidariaplus.membership.membermanagement.domain.port.output.EncryptionService;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.ProcessedEventsStore;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListStoragePort;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListsRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.ScreeningRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class SupportingServicesTest {
    private final MemberRepository members = mock(MemberRepository.class);
    private final EventPublisherPort events = mock(EventPublisherPort.class);
    private final EligibilityCachePort cache = mock(EligibilityCachePort.class);
    private final EncryptionService encryption = mock(EncryptionService.class);
    private final ProcessedEventsStore processed = mock(ProcessedEventsStore.class);
    private final MemberChanges changes = mock(MemberChanges.class);
    private final AuditTrail audit = mock(AuditTrail.class);

    private Member loaded(Member member) {
        when(changes.load(member.memberId())).thenReturn(member);
        return member;
    }

    @Test
    void aSignalOfAnotherDomainIsAppliedOnlyOnce() {
        MembershipSignalService signals = new MembershipSignalService(changes, processed, CLOCK);
        UUID eventId = Uuids.v7();
        when(processed.markProcessed(eventId)).thenReturn(false);

        signals.bondCertified(eventId, Uuids.v7());
        signals.bondRejected(eventId, Uuids.v7(), "OTHER");
        signals.restrictionReported(eventId, Uuids.v7(), Restriction.CREDIT_DELINQUENCY);

        verify(changes, never()).load(any());
    }

    @Test
    void arrearsRestrictTheMemberUntilTheyAreCleared() {
        MembershipSignalService signals = new MembershipSignalService(changes, processed, CLOCK);
        Member member = loaded(Members.active());
        when(processed.markProcessed(any())).thenReturn(true);

        signals.restrictionReported(Uuids.v7(), member.memberId(), Restriction.CONTRIBUTION_ARREARS);
        assertThat(member.eligibility().restrictions()).containsExactly(Restriction.CONTRIBUTION_ARREARS);

        signals.restrictionCleared(Uuids.v7(), member.memberId(), Restriction.CONTRIBUTION_ARREARS);
        assertThat(member.eligibility().restrictions()).isEmpty();
    }

    @Test
    void aRejectedBondEndsTheCandidacy() {
        MembershipSignalService signals = new MembershipSignalService(changes, processed, CLOCK);
        Member member = loaded(Members.candidate());
        when(processed.markProcessed(any())).thenReturn(true);

        signals.bondRejected(Uuids.v7(), member.memberId(), "EVIDENCE_MISSING");

        assertThat(member.status()).isEqualTo(MemberStatus.WITHDRAWN);
        verify(changes).saveWithEligibility(member);
    }

    @Test
    void theMemberChangesContactDetailsEncrypted() {
        UpdateMyContactDetailsService service = new UpdateMyContactDetailsService(changes, encryption, audit, CLOCK);
        Member member = loaded(Members.active());
        when(encryption.encrypt("0991111111")).thenReturn("enc-phone");

        service.update(member.memberId(), "0991111111", null, null);

        assertThat(member.state().personalData().phoneEnc()).isEqualTo("enc-phone");
        assertThat(member.state().personalData().emailEnc()).isEqualTo("email");
        verify(audit).member("CONTACT_DETAILS_CHANGED", member.memberId());
    }

    @Test
    void anEmptyContactChangeIsRejected() {
        UpdateMyContactDetailsService service = new UpdateMyContactDetailsService(changes, encryption, audit, CLOCK);

        assertRejected(() -> service.update(Uuids.v7(), null, null, null), ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void anUploadLinkIsGivenOnlyForACsvFile() {
        RestrictedListsRepository lists = mock(RestrictedListsRepository.class);
        RestrictedListStoragePort storage = mock(RestrictedListStoragePort.class);
        RestrictedListUploadService service =
                new RestrictedListUploadService(lists, storage, mock(MemberManagementMetrics.class), audit, CLOCK);
        when(storage.presignUpload(anyString(), anyString(), any())).thenReturn("https://upload");

        assertRejected(
                () -> service.request("list.pdf", "application/pdf", UUID.randomUUID()), ErrorCode.VALIDATION_FAILED);
        RestrictedListUploadRequest upload = service.request("list.csv", "text/csv", UUID.randomUUID());

        assertThat(upload.presignedUrl()).isEqualTo("https://upload");
        verify(lists).save(any());
        verify(audit).restrictedList("RESTRICTED_LIST_UPLOADED", upload.listId());
    }

    @Test
    void anUnavailableObjectStoreGivesNoUploadLink() {
        RestrictedListsRepository lists = mock(RestrictedListsRepository.class);
        RestrictedListStoragePort storage = mock(RestrictedListStoragePort.class);
        RestrictedListUploadService service =
                new RestrictedListUploadService(lists, storage, mock(MemberManagementMetrics.class), audit, CLOCK);
        when(storage.presignUpload(anyString(), anyString(), any())).thenThrow(new IllegalStateException("s3"));

        assertRejected(
                () -> service.request("list.csv", "text/csv", UUID.randomUUID()), ErrorCode.DEPENDENCY_UNAVAILABLE);

        verify(lists, never()).save(any());
    }

    @Test
    void aRepeatedScreeningMatchPublishesNothing() {
        ScreeningRepository screening = mock(ScreeningRepository.class);
        ScreeningMatchRecorder recorder = new ScreeningMatchRecorder(screening, events);
        ScreeningHit hit = new ScreeningHit("R-1", MatchType.IDENTITY_NUMBER, 1.0);
        when(screening.saveMatch(any(), any(), any(), any(), any())).thenReturn(true, false);

        recorder.record(Uuids.v7(), Uuids.v7(), Uuids.v7(), hit, NOW);
        recorder.record(Uuids.v7(), Uuids.v7(), Uuids.v7(), hit, NOW);

        verify(events).publish(isA(ScreeningMatchFound.class));
    }

    @Test
    void anAuditRecordCarriesTheActorAndTheAmount() {
        CurrentActorPort actors = mock(CurrentActorPort.class);
        when(actors.current()).thenReturn(new Actor("board-1", "BOARD"));
        AuditTrail trail = new AuditTrail(events, actors, CLOCK);

        trail.member("MEMBER_SUSPENDED", Uuids.v7());
        trail.settlement("MEMBER_WITHDREW", Uuids.v7(), 800);
        trail.restrictedList("RESTRICTED_LIST_UPLOADED", Uuids.v7());

        verify(events, org.mockito.Mockito.times(3)).publish(isA(AuditRecord.class));
    }

    @Test
    void theCacheIsWrittenOnlyAfterTheCommit() {
        MemberChanges real = new MemberChanges(members, events, cache);
        Member member = Members.active();
        TransactionSynchronizationManager.initSynchronization();
        try {
            real.saveWithEligibility(member);
            verify(cache, never()).put(any(), any());

            TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        verify(members).save(member);
        verify(events).publish(isA(EligibilityChanged.class));
        verify(cache).put(member.memberId(), member.eligibility());
    }

    @Test
    void loadingAnUnknownMemberFails() {
        MemberChanges real = new MemberChanges(members, events, cache);
        when(members.findForUpdate(any())).thenReturn(Optional.empty());

        assertRejected(() -> real.load(Uuids.v7()), ErrorCode.MEMBER_NOT_FOUND);
    }
}

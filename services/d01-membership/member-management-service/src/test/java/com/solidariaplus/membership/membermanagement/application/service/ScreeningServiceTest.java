package com.solidariaplus.membership.membermanagement.application.service;

import static com.solidariaplus.membership.membermanagement.application.service.Members.CLOCK;
import static com.solidariaplus.membership.membermanagement.application.service.Members.NOW;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import com.solidariaplus.membership.membermanagement.domain.error.InvalidRestrictedListException;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedEntry;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedListStatus;
import com.solidariaplus.membership.membermanagement.domain.model.ScreeningList;
import com.solidariaplus.membership.membermanagement.domain.model.ScreeningSubject;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import com.solidariaplus.membership.membermanagement.domain.port.output.EncryptionService;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListParser;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListStoragePort;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListsRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.ScreeningRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ScreeningServiceTest {
    private static final byte[] CONTENT = {1};
    private static final String LISTED = "1710034065";

    private final RestrictedListsRepository lists = mock(RestrictedListsRepository.class);
    private final ScreeningRepository screening = mock(ScreeningRepository.class);
    private final RestrictedListStoragePort storage = mock(RestrictedListStoragePort.class);
    private final RestrictedListParser parser = mock(RestrictedListParser.class);
    private final ScreeningMatchRecorder recorder = mock(ScreeningMatchRecorder.class);
    private final EncryptionService encryption = mock(EncryptionService.class);
    private final MemberManagementMetrics metrics = mock(MemberManagementMetrics.class);
    private final ScreeningService service =
            new ScreeningService(lists, screening, storage, parser, recorder, encryption, metrics, CLOCK, 0.92);
    private final UUID listId = Uuids.v7();

    private void uploadedList(Instant expiresAt) {
        ScreeningList list = new ScreeningList(listId, "key", RestrictedListStatus.PENDING_UPLOAD, expiresAt);
        when(lists.findByStatus(RestrictedListStatus.PENDING_UPLOAD, RestrictedListStatus.SCREENING))
                .thenReturn(List.of(list));
    }

    private ScreeningSubject subject(String identityNumber) {
        UUID memberId = Uuids.v7();
        when(encryption.decrypt("id:" + memberId)).thenReturn(identityNumber);
        when(encryption.decrypt("name:" + memberId)).thenReturn("Someone Else");
        return new ScreeningSubject(memberId, "id:" + memberId, "name:" + memberId);
    }

    private void listContent() {
        when(storage.read("key")).thenReturn(Optional.of(CONTENT));
        when(parser.parse(CONTENT)).thenReturn(List.of(new RestrictedEntry("R-1", LISTED, null)));
    }

    @Test
    void aListThatWasNeverUploadedExpires() {
        uploadedList(NOW.minusSeconds(120));
        when(storage.read("key")).thenReturn(Optional.empty());

        service.screenUploadedLists();

        verify(lists).updateStatus(listId, RestrictedListStatus.EXPIRED, null, 0);
    }

    @Test
    void aListStillWithinItsUploadTimeIsLeftPending() {
        uploadedList(NOW.plusSeconds(60));
        when(storage.read("key")).thenReturn(Optional.empty());

        service.screenUploadedLists();

        verify(lists, never()).updateStatus(any(), any(), any(), anyInt());
    }

    @Test
    void anInvalidFileRejectsTheList() {
        uploadedList(NOW);
        when(storage.read("key")).thenReturn(Optional.of(CONTENT));
        when(parser.parse(CONTENT)).thenThrow(new InvalidRestrictedListException("BAD_HEADER"));

        service.screenUploadedLists();

        verify(lists).updateStatus(listId, RestrictedListStatus.REJECTED, "BAD_HEADER", 0);
        verify(metrics).recordScreeningFailure("invalid_list");
    }

    @Test
    void aListedMemberIsRecordedAndTheListIsDone() {
        uploadedList(NOW);
        listContent();
        ScreeningSubject listed = subject(LISTED);
        when(screening.subjectsAfter(isNull(), anyInt())).thenReturn(List.of(listed));
        when(screening.subjectsAfter(eq(listed.memberId()), anyInt())).thenReturn(List.of());

        service.screenUploadedLists();

        verify(recorder).record(eq(listed.memberId()), eq(listId), any(), any(), eq(NOW));
        verify(lists).updateStatus(listId, RestrictedListStatus.SCREENED, null, 1);
    }

    @Test
    void anUnreadableMemberKeepsTheListPendingForARetry() {
        uploadedList(NOW);
        listContent();
        UUID memberId = Uuids.v7();
        when(encryption.decrypt("broken")).thenThrow(new IllegalStateException("cannot decrypt"));
        when(screening.subjectsAfter(isNull(), anyInt()))
                .thenReturn(List.of(new ScreeningSubject(memberId, "broken", "broken")));
        when(screening.subjectsAfter(eq(memberId), anyInt())).thenReturn(List.of());

        service.screenUploadedLists();

        verify(lists, never()).updateStatus(eq(listId), eq(RestrictedListStatus.SCREENED), any(), anyInt());
        verify(metrics).recordScreeningFailure("list");
    }

    @Test
    void anAdmittedMemberIsScreenedAgainstTheListsInForce() {
        ScreeningSubject member = subject("1700000000");
        when(screening.admittedNotScreened(anyInt())).thenReturn(List.of(member));
        when(lists.findByStatus(RestrictedListStatus.SCREENING, RestrictedListStatus.SCREENED))
                .thenReturn(List.of(new ScreeningList(listId, "key", RestrictedListStatus.SCREENED, NOW)));
        listContent();

        service.screenAdmittedMembers();

        verify(screening).markScreened(member.memberId(), NOW);
        verify(recorder, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void aMissingListLeavesTheAdmittedMembersPending() {
        ScreeningSubject member = subject("1700000000");
        when(screening.admittedNotScreened(anyInt())).thenReturn(List.of(member));
        when(lists.findByStatus(RestrictedListStatus.SCREENING, RestrictedListStatus.SCREENED))
                .thenReturn(List.of(new ScreeningList(listId, "key", RestrictedListStatus.SCREENED, NOW)));
        when(storage.read("key")).thenReturn(Optional.empty());

        service.screenAdmittedMembers();

        verify(screening, never()).markScreened(any(), any());
        verify(metrics).recordScreeningFailure("admission");
    }
}

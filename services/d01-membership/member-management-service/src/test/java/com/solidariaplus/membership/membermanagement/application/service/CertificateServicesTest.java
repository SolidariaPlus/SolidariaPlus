package com.solidariaplus.membership.membermanagement.application.service;

import static com.solidariaplus.membership.membermanagement.application.service.Members.CLOCK;
import static com.solidariaplus.membership.membermanagement.application.service.Members.NOW;
import static com.solidariaplus.membership.membermanagement.application.service.Members.TODAY;
import static com.solidariaplus.membership.membermanagement.application.service.Members.assertRejected;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.event.AuditRecord;
import com.solidariaplus.membership.membermanagement.domain.model.Actor;
import com.solidariaplus.membership.membermanagement.domain.model.CertificateLink;
import com.solidariaplus.membership.membermanagement.domain.model.ContributionCertificate;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.port.output.CertificateRenderer;
import com.solidariaplus.membership.membermanagement.domain.port.output.CertificateStoragePort;
import com.solidariaplus.membership.membermanagement.domain.port.output.CertificatesRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.EncryptionService;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class CertificateServicesTest {
    private static final Actor TELLER = new Actor("teller", "TELLER");

    private final MemberRepository members = mock(MemberRepository.class);
    private final CertificatesRepository certificates = mock(CertificatesRepository.class);
    private final CertificateStoragePort storage = mock(CertificateStoragePort.class);
    private final CertificateRenderer renderer = mock(CertificateRenderer.class);
    private final EncryptionService encryption = mock(EncryptionService.class);
    private final EventPublisherPort events = mock(EventPublisherPort.class);
    private final MemberManagementMetrics metrics = mock(MemberManagementMetrics.class);
    private final CertificateDownloadService downloads =
            new CertificateDownloadService(members, certificates, storage, events, metrics, CLOCK);
    private final CertificateGenerationService generation =
            new CertificateGenerationService(certificates, members, encryption, renderer, storage, metrics, CLOCK);

    private Member stored(Member member) {
        when(members.findById(member.memberId())).thenReturn(Optional.of(member));
        return member;
    }

    private Member withCertificate() {
        Member member = stored(Members.active());
        when(certificates.findByMemberId(member.memberId()))
                .thenReturn(Optional.of(new ContributionCertificate(member.memberId(), 12, "key", TODAY, NOW)));
        return member;
    }

    @Test
    void anUnknownMemberHasNoCertificate() {
        when(members.findById(any())).thenReturn(Optional.empty());

        assertRejected(() -> downloads.download(Members.active().memberId(), TELLER), ErrorCode.MEMBER_NOT_FOUND);
    }

    @Test
    void onlyAnActiveMemberDownloadsTheCertificate() {
        Member member = stored(Members.candidate());

        assertRejected(() -> downloads.download(member.memberId(), TELLER), ErrorCode.MEMBER_NOT_ELIGIBLE);
    }

    @Test
    void aCertificateNotYetGeneratedIsReportedAsUnavailable() {
        Member member = stored(Members.active());
        when(certificates.findByMemberId(member.memberId())).thenReturn(Optional.empty());

        assertRejected(() -> downloads.download(member.memberId(), TELLER), ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    @Test
    void theLinkLastsFiveMinutesAndTheAccessIsRecorded() {
        Member member = withCertificate();
        when(storage.presignDownload("key", "certificate-12.pdf", Duration.ofMinutes(5)))
                .thenReturn("https://signed");

        CertificateLink link = downloads.download(member.memberId(), TELLER);

        assertThat(link.downloadUrl()).isEqualTo("https://signed");
        assertThat(link.expiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(5)));
        verify(events).publish(isA(AuditRecord.class));
    }

    @Test
    void noRecordNoDocument() {
        Member member = withCertificate();
        when(storage.presignDownload(anyString(), anyString(), any())).thenReturn("https://signed");
        doThrow(new DataAccessResourceFailureException("down")).when(events).publish(any());

        assertRejected(() -> downloads.download(member.memberId(), TELLER), ErrorCode.ACCESS_RECORD_FAILED);
    }

    @Test
    void aSigningFailureIsAnUnavailableDependencyAndNothingIsRecorded() {
        Member member = withCertificate();
        when(storage.presignDownload(anyString(), anyString(), any())).thenThrow(new IllegalStateException("s3"));

        assertRejected(() -> downloads.download(member.memberId(), TELLER), ErrorCode.DEPENDENCY_UNAVAILABLE);

        verify(events, never()).publish(any());
    }

    @Test
    void aPendingCertificateIsRenderedStoredAndSaved() {
        Member member = stored(Members.active());
        byte[] pdf = {1, 2};
        when(certificates.findMembersWithoutCertificate(anyInt())).thenReturn(List.of(member.memberId()));
        when(encryption.decrypt("name")).thenReturn("Synthetic Person");
        when(renderer.render(any())).thenReturn(pdf);

        generation.generatePending();

        verify(storage).store(ContributionCertificate.objectKeyOf(member.memberId(), 12), pdf);
        verify(certificates).save(any());
        verify(metrics).recordCertificateGeneration("success");
    }

    @Test
    void aFailedGenerationStaysPending() {
        Member member = stored(Members.active());
        when(certificates.findMembersWithoutCertificate(anyInt())).thenReturn(List.of(member.memberId()));
        when(renderer.render(any())).thenThrow(new IllegalStateException("font"));

        generation.generatePending();

        verify(certificates, never()).save(any());
        verify(metrics).recordCertificateGeneration("failure");
    }
}

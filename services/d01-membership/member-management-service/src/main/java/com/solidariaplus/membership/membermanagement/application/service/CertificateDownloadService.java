package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.event.AuditRecord;
import com.solidariaplus.membership.membermanagement.domain.model.Actor;
import com.solidariaplus.membership.membermanagement.domain.model.CertificateLink;
import com.solidariaplus.membership.membermanagement.domain.model.ContributionCertificate;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import com.solidariaplus.membership.membermanagement.domain.port.output.CertificateStoragePort;
import com.solidariaplus.membership.membermanagement.domain.port.output.CertificatesRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Signs a download link for an issued certificate. The access record is committed in the same
 * transaction before the link is returned: no record, no document (ADR-006). Who may ask is checked
 * by the caller.
 */
@Service
@Transactional
public class CertificateDownloadService {
    private static final Logger LOG = LoggerFactory.getLogger(CertificateDownloadService.class);
    static final Duration VALIDITY = Duration.ofMinutes(5);

    private final MemberRepository members;
    private final CertificatesRepository certificates;
    private final CertificateStoragePort storage;
    private final EventPublisherPort events;
    private final MemberManagementMetrics metrics;
    private final Clock clock;

    public CertificateDownloadService(
            MemberRepository members,
            CertificatesRepository certificates,
            CertificateStoragePort storage,
            EventPublisherPort events,
            MemberManagementMetrics metrics,
            Clock clock) {
        this.members = members;
        this.certificates = certificates;
        this.storage = storage;
        this.events = events;
        this.metrics = metrics;
        this.clock = clock;
    }

    public CertificateLink download(UUID memberId, Actor actor) {
        Member member = members.findById(memberId).orElseThrow(() -> new DomainException(ErrorCode.MEMBER_NOT_FOUND));
        if (member.status() != MemberStatus.ACTIVE) {
            throw new DomainException(ErrorCode.MEMBER_NOT_ELIGIBLE);
        }
        // Absent only while the background generation has not finished: the client retries.
        ContributionCertificate certificate = certificates
                .findByMemberId(memberId)
                .orElseThrow(() -> new DomainException(ErrorCode.DEPENDENCY_UNAVAILABLE));
        Instant now = clock.instant();
        String url = sign(certificate);
        record(memberId, actor, now);
        return new CertificateLink(url, now.plus(VALIDITY));
    }

    private String sign(ContributionCertificate certificate) {
        try {
            return storage.presignDownload(
                    certificate.objectKey(), "certificate-" + certificate.certificateNumber() + ".pdf", VALIDITY);
        } catch (RuntimeException e) {
            metrics.recordDependencyFailure("s3", "presign_certificate_download");
            LOG.error(
                    "Certificate link signing failed (error_type={})",
                    e.getClass().getSimpleName());
            throw new DomainException(ErrorCode.DEPENDENCY_UNAVAILABLE);
        }
    }

    private void record(UUID memberId, Actor actor, Instant now) {
        try {
            events.publish(new AuditRecord(
                    Uuids.v7(),
                    "ACCESS",
                    "CERTIFICATE_DOWNLOADED",
                    actor.subject(),
                    actor.role(),
                    "Member",
                    memberId.toString(),
                    null,
                    "SUCCESS",
                    now));
        } catch (DataAccessException e) {
            LOG.error("Access record failed (error_type={})", e.getClass().getSimpleName());
            throw new DomainException(ErrorCode.ACCESS_RECORD_FAILED);
        }
    }
}

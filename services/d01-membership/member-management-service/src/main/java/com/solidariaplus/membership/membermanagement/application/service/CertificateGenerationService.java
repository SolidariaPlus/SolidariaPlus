package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import com.solidariaplus.membership.membermanagement.domain.model.CertificateData;
import com.solidariaplus.membership.membermanagement.domain.model.ContributionCertificate;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.port.output.CertificateRenderer;
import com.solidariaplus.membership.membermanagement.domain.port.output.CertificateStoragePort;
import com.solidariaplus.membership.membermanagement.domain.port.output.CertificatesRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.EncryptionService;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Background generation of certificates: every Active member without a current document gets one, so
 * downloads only have to sign a link. A failure is retried on the next run. Running it twice is
 * harmless because the object key and the row are the same.
 */
@Service
public class CertificateGenerationService {
    private static final Logger LOG = LoggerFactory.getLogger(CertificateGenerationService.class);
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("America/Guayaquil");
    private static final int BATCH = 20;

    private final CertificatesRepository certificates;
    private final MemberRepository members;
    private final EncryptionService encryption;
    private final CertificateRenderer renderer;
    private final CertificateStoragePort storage;
    private final MemberManagementMetrics metrics;
    private final Clock clock;

    public CertificateGenerationService(
            CertificatesRepository certificates,
            MemberRepository members,
            EncryptionService encryption,
            CertificateRenderer renderer,
            CertificateStoragePort storage,
            MemberManagementMetrics metrics,
            Clock clock) {
        this.certificates = certificates;
        this.members = members;
        this.encryption = encryption;
        this.renderer = renderer;
        this.storage = storage;
        this.metrics = metrics;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.certificates.generation-interval:5s}")
    public void generatePending() {
        certificates.findMembersWithoutCertificate(BATCH).forEach(this::generate);
    }

    private void generate(UUID memberId) {
        try {
            Member member = members.findById(memberId).orElseThrow();
            int number = member.certificateNumber();
            LocalDate issuedOn = LocalDate.ofInstant(clock.instant(), BUSINESS_ZONE);
            byte[] pdf = renderer.render(new CertificateData(
                    number,
                    encryption.decrypt(member.state().personalData().fullNameEnc()),
                    member.memberNumber(),
                    issuedOn));
            String objectKey = ContributionCertificate.objectKeyOf(memberId, number);
            storage.store(objectKey, pdf);
            certificates.save(new ContributionCertificate(memberId, number, objectKey, issuedOn, clock.instant()));
            metrics.recordCertificateGeneration("success");
        } catch (RuntimeException e) {
            metrics.recordCertificateGeneration("failure");
            // Only the member id and the error type: the message could carry personal data or a URL.
            LOG.error(
                    "Certificate generation failed (member_id={}, error_type={})",
                    memberId,
                    e.getClass().getSimpleName());
        }
    }
}

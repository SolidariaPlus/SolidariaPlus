package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Issued certificate of accumulated contributions (RF-01-12). The document itself is a private S3
 * object; {@code objectKey} never leaves the service as a value of its own.
 */
public record ContributionCertificate(
        UUID memberId, int certificateNumber, String objectKey, LocalDate issuedOn, Instant generatedAt) {

    /** One object per member and certificate number, so generating it again overwrites it. */
    public static String objectKeyOf(UUID memberId, int certificateNumber) {
        return "contribution-certificates/" + memberId + "/" + certificateNumber + ".pdf";
    }
}

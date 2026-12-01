package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;

/** Temporary download link of a certificate. */
public record CertificateLink(String downloadUrl, Instant expiresAt) {}

package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.LocalDate;

/** What the certificate document states (RF-01-12). */
public record CertificateData(int certificateNumber, String holderName, String memberNumber, LocalDate issuedOn) {}

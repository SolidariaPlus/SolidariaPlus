package com.solidariaplus.savings.interestandcontributions.domain.dues;

import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import java.time.Instant;
import java.util.UUID;

/** A collection received from MS-08; {@code unapplied} is what no due absorbed. */
public record ContributionPayment(
        UUID paymentId,
        UUID transactionId,
        UUID memberId,
        MoneyCents amount,
        MoneyCents unapplied,
        Instant receivedAt) {}

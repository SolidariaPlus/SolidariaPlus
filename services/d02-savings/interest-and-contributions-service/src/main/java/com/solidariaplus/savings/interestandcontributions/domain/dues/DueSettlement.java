package com.solidariaplus.savings.interestandcontributions.domain.dues;

import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import java.time.Instant;
import java.util.UUID;

/** Part of a payment applied to a due; {@code reversedAt} is set when the payment is reversed. */
public record DueSettlement(UUID paymentId, UUID dueId, MoneyCents amount, Instant reversedAt) {

    public boolean isReversed() {
        return reversedAt != null;
    }

    public DueSettlement reversed(Instant at) {
        return new DueSettlement(paymentId, dueId, amount, at);
    }
}

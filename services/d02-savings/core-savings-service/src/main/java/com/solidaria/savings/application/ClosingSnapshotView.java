package com.solidaria.savings.application;

import java.time.Instant;
import java.time.LocalDate;

/** Balance of an account at the close (23:59:59.999 America/Guayaquil) of a business date (RF-03-09). */
public record ClosingSnapshotView(
        String accountId,
        LocalDate businessDate,
        long balanceCents,
        long heldCents,
        String currencyCode,
        Instant closedAt) {

    public long availableCents() {
        return balanceCents - heldCents;
    }
}

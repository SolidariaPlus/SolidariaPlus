package com.solidaria.savings.application;

import java.time.Instant;

/** Read model of an account as the projection holds it. {@code availableCents = balanceCents - heldCents}. */
public record AccountProjectionView(
        String accountId,
        String memberId,
        long balanceCents,
        long heldCents,
        long availableCents,
        String status,
        int version,
        Instant openedAt,
        Instant updatedAt) {}

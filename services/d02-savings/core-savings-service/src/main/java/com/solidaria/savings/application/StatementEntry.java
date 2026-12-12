package com.solidaria.savings.application;

import java.time.Instant;

/**
 * One movement of an account statement, read from the event stream.
 *
 * @param signedAmountCents positive for credits and interest, negative for debits
 */
public record StatementEntry(
        String movementId,
        long sequenceNumber,
        Instant recordedAt,
        String type,
        long signedAmountCents,
        String descriptionCode) {}

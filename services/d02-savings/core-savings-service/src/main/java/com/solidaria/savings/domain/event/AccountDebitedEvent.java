package com.solidaria.savings.domain.event;

import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;

/**
 * Event emitted when an account is debited.
 */
public record AccountDebitedEvent(
        String accountId,

        String memberId,

        MoneyCents amount,

        String currencyCode,

        String descriptionCode,

        String idempotencyKey,

        Instant recordedAt)
        implements DomainEvent {}

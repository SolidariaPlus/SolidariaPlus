package com.solidaria.savings.domain.event;

import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;

/**
 * Event emitted when a hold is placed on an account.
 */
public record HoldPlacedEvent(
        String accountId,

        String memberId,

        String holdId,

        HoldType type,

        MoneyCents amount,

        Instant expiresAt,

        String reasonCode,

        String idempotencyKey,

        Instant placedAt)
        implements DomainEvent {}

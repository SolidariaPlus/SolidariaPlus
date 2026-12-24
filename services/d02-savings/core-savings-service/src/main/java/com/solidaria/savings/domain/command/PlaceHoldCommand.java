package com.solidaria.savings.domain.command;

import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;

/**
 * Command to place a hold on an account.
 */
public record PlaceHoldCommand(
        String accountId,

        String memberId,

        String holdId,

        HoldType type,

        MoneyCents amount,

        Instant expiresAt,

        String reasonCode,

        String idempotencyKey,

        Instant placedAt) {}

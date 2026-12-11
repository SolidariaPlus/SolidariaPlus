package com.solidaria.savings.domain.command;

import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;

/**
 * Command to credit an account.
 */
public record CreditAccountCommand(
        String accountId,

        String memberId,

        MoneyCents amount,

        String currencyCode,

        String descriptionCode,

        String idempotencyKey,

        Instant recordedAt) {}

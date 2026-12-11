package com.solidaria.savings.domain.command;

import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;

/**
 * Command to open a new savings account.
 */
public record OpenAccountCommand(
        String accountId, String memberId, MoneyCents openingBalance, String currencyCode, Instant openedAt) {}

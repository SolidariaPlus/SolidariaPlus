package com.solidaria.savings.domain.command;

import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;

/**
 * Command to credit interest to an account.
 */
public record ApplyInterestCommand(
        String accountId, String memberId, MoneyCents interestAmount, String currencyCode, Instant creditedAt) {}

package com.solidariaplus.savings.interestandcontributions.domain.interest;

import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Interest of a month to credit to an account; {@code (accountId, periodMonth)} is its natural key. */
public record MonthlyCredit(UUID accountId, YearMonth periodMonth, MoneyCents amount, UUID commandId) {

    public MonthlyCredit {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(periodMonth, "periodMonth");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(commandId, "commandId");
    }

    /**
     * Rounds the exact accrued cents once, HALF_UP (RF-04-03). Empty when it rounds to nothing. The command id depends
     * only on the natural key, so a repeated instruction is credited once.
     */
    public static Optional<MonthlyCredit> of(UUID accountId, YearMonth periodMonth, BigDecimal accruedCents) {
        long cents = accruedCents.setScale(0, RoundingMode.HALF_UP).longValueExact();
        if (cents == 0) {
            return Optional.empty();
        }
        String key = "interest-credit:" + accountId + ":" + periodMonth;
        UUID commandId = UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
        return Optional.of(new MonthlyCredit(accountId, periodMonth, MoneyCents.of(cents), commandId));
    }
}

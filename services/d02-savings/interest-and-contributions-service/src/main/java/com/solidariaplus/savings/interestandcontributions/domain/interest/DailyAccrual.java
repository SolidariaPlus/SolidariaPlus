package com.solidariaplus.savings.interestandcontributions.domain.interest;

import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** Interest of one account and day; {@code (accountId, accrualDate)} is its natural key (RF-04-02). */
public record DailyAccrual(UUID accountId, LocalDate accrualDate, MoneyCents closingBalance, BigDecimal accruedCents) {

    /** Decimals of a cent kept until the monthly credit: numeric(18,6). */
    public static final int SCALE = 6;

    public DailyAccrual {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(accrualDate, "accrualDate");
        Objects.requireNonNull(closingBalance, "closingBalance");
        Objects.requireNonNull(accruedCents, "accruedCents");
    }
}

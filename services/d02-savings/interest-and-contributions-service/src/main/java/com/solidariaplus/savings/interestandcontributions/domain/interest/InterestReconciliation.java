package com.solidariaplus.savings.interestandcontributions.domain.interest;

import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import java.math.BigDecimal;
import java.time.YearMonth;

/** Accrued against credited interest of a closed month (RF-04-13). */
public record InterestReconciliation(
        YearMonth periodMonth, BigDecimal accruedCents, MoneyCents credited, int accountsCount) {

    /** One rounding per account moves at most half a cent. */
    private static final BigDecimal HALF_CENT = new BigDecimal("0.5");

    /** Credited minus accrued, in cents. */
    public BigDecimal differenceCents() {
        return BigDecimal.valueOf(credited.cents()).subtract(accruedCents);
    }

    public BigDecimal toleranceCents() {
        return HALF_CENT.multiply(BigDecimal.valueOf(accountsCount));
    }

    public boolean withinTolerance() {
        return differenceCents().abs().compareTo(toleranceCents()) <= 0;
    }
}

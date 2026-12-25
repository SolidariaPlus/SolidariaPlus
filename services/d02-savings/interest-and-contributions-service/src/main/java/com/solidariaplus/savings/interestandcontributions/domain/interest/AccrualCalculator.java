package com.solidariaplus.savings.interestandcontributions.domain.interest;

import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** Daily interest on a closing balance (RF-04-01). */
public record AccrualCalculator(DayCountBasis basis) {

    public AccrualCalculator {
        Objects.requireNonNull(basis, "basis");
    }

    public DailyAccrual accrue(UUID accountId, LocalDate date, MoneyCents closingBalance, InterestRate rate) {
        BigDecimal accrued = BigDecimal.valueOf(closingBalance.cents())
                .multiply(rate.annualRate())
                .divide(BigDecimal.valueOf(basis.daysInYearOf(date)), DailyAccrual.SCALE, RoundingMode.HALF_UP);
        return new DailyAccrual(accountId, date, closingBalance, accrued);
    }
}

package com.solidariaplus.savings.interestandcontributions.domain.interest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class InterestTest {

    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final LocalDate DAY = LocalDate.of(2027, 1, 15);

    private static InterestRate rate(String annual, LocalDate from) {
        return new InterestRate("SAVINGS", new BigDecimal(annual), from, Instant.EPOCH);
    }

    @Test
    void accruesTheAcceptanceExampleExactly() {
        DailyAccrual accrual = new AccrualCalculator(DayCountBasis.FIXED_365)
                .accrue(ACCOUNT, DAY, MoneyCents.of(100_000), rate("0.0365", DAY));

        assertThat(accrual.accruedCents()).isEqualByComparingTo("10");
        assertThat(accrual.accruedCents().scale()).isEqualTo(6);
    }

    @ParameterizedTest
    @CsvSource({
        "FIXED_365,     2028-02-29, 10.000000",
        "ACTUAL_ACTUAL, 2028-02-29,  9.972678",
        "ACTUAL_ACTUAL, 2027-02-28, 10.000000"
    })
    void leapYearsFollowTheBasis(DayCountBasis basis, LocalDate date, String expected) {
        DailyAccrual accrual =
                new AccrualCalculator(basis).accrue(ACCOUNT, date, MoneyCents.of(100_000), rate("0.0365", date));

        assertThat(accrual.accruedCents()).isEqualByComparingTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"333.33, 333", "333.50, 334", "0.50, 1"})
    void theMonthlyCreditRoundsHalfUpOnce(String accrued, long cents) {
        MonthlyCredit credit = MonthlyCredit.of(ACCOUNT, YearMonth.of(2027, 1), new BigDecimal(accrued))
                .orElseThrow();

        assertThat(credit.amount()).isEqualTo(MoneyCents.of(cents));
    }

    @Test
    void theSameAccountAndMonthAlwaysGetTheSameCommand() {
        YearMonth january = YearMonth.of(2027, 1);
        UUID first =
                MonthlyCredit.of(ACCOUNT, january, BigDecimal.TEN).orElseThrow().commandId();

        assertThat(MonthlyCredit.of(ACCOUNT, january, BigDecimal.ONE)
                        .orElseThrow()
                        .commandId())
                .isEqualTo(first);
        assertThat(MonthlyCredit.of(ACCOUNT, january.plusMonths(1), BigDecimal.TEN)
                        .orElseThrow()
                        .commandId())
                .isNotEqualTo(first);
        assertThat(MonthlyCredit.of(ACCOUNT, january, new BigDecimal("0.49"))).isEmpty();
    }

    @Test
    void rejectsARateAboveTheCeilingAndReportsIt() {
        InterestRatePolicy policy = new InterestRatePolicy(new BigDecimal("0.10"));

        policy.requireAllowed(rate("0.10", DAY));
        assertThatThrownBy(() -> policy.requireAllowed(rate("0.100001", DAY)))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("0.10");
    }

    @Test
    void picksTheLatestRateThatAlreadyApplies() {
        InterestRatePolicy policy = new InterestRatePolicy(BigDecimal.ONE);
        InterestRate old = rate("0.02", DAY.minusYears(1));
        InterestRate current = rate("0.03", DAY);
        InterestRate future = rate("0.04", DAY.plusDays(1));
        InterestRate other = new InterestRate("TERM", BigDecimal.ONE, DAY, Instant.EPOCH);

        assertThat(policy.inForce(List.of(future, old, current, other), "SAVINGS", DAY))
                .contains(current);
        assertThat(policy.inForce(List.of(future), "SAVINGS", DAY)).isEmpty();
        assertThat(current.version()).isEqualTo("SAVINGS@2027-01-15");
    }

    @ParameterizedTest
    @CsvSource(
            value = {"SAVINGS,-0.01", "SAVINGS,0.0000001", "' ',0.01", "null,0.01", "SAVINGS,null"},
            nullValues = "null")
    void rejectsInvalidRates(String product, BigDecimal annual) {
        assertThatThrownBy(() -> new InterestRate(product, annual, DAY, Instant.EPOCH))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void reconcilesWithinHalfACentPerAccount() {
        InterestReconciliation within = new InterestReconciliation(
                YearMonth.of(2027, 1), new BigDecimal("999.000001"), MoneyCents.of(1_000), 2);
        InterestReconciliation outside =
                new InterestReconciliation(YearMonth.of(2027, 1), new BigDecimal("998.9"), MoneyCents.of(1_000), 2);

        assertThat(within.differenceCents()).isEqualByComparingTo("0.999999");
        assertThat(within.withinTolerance()).isTrue();
        assertThat(outside.withinTolerance()).isFalse();
    }
}

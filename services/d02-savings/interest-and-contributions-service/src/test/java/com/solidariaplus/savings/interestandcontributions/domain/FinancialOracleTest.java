package com.solidariaplus.savings.interestandcontributions.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Settlement;
import com.solidariaplus.savings.interestandcontributions.domain.dues.SettlementPolicy;
import com.solidariaplus.savings.interestandcontributions.domain.interest.AccrualCalculator;
import com.solidariaplus.savings.interestandcontributions.domain.interest.DayCountBasis;
import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestRate;
import com.solidariaplus.savings.interestandcontributions.domain.interest.MonthlyCredit;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Checks the money rules against a second implementation that uses only integer arithmetic. The seed is fixed, so a
 * failure repeats.
 */
class FinancialOracleTest {

    private static final BigInteger MICRO = BigInteger.valueOf(1_000_000);

    @ParameterizedTest
    @CsvSource({"FIXED_365, 2027-01", "FIXED_365, 2024-02", "ACTUAL_ACTUAL, 2024-02", "ACTUAL_ACTUAL, 2027-12"})
    void monthlyCreditsMatchTheOracleToTheCent(DayCountBasis basis, YearMonth month) {
        Random random = new Random(month.hashCode() + basis.ordinal());
        AccrualCalculator calculator = new AccrualCalculator(basis);
        for (int account = 0; account < 2_000; account++) {
            long rateMicro = random.nextInt(100_001);
            InterestRate rate =
                    new InterestRate("SAVINGS", BigDecimal.valueOf(rateMicro, 6), month.atDay(1), Instant.EPOCH);
            BigInteger yearDays = BigInteger.valueOf(
                    basis == DayCountBasis.FIXED_365 ? 365 : month.atDay(1).lengthOfYear());
            BigDecimal accrued = BigDecimal.ZERO;
            BigInteger expectedMicroCents = BigInteger.ZERO;
            for (LocalDate day = month.atDay(1); !day.isAfter(month.atEndOfMonth()); day = day.plusDays(1)) {
                long balance = random.nextInt(50_000_000);
                accrued = accrued.add(calculator
                        .accrue(new UUID(1, account), day, MoneyCents.of(balance), rate)
                        .accruedCents());
                expectedMicroCents = expectedMicroCents.add(
                        halfUp(BigInteger.valueOf(balance).multiply(BigInteger.valueOf(rateMicro)), yearDays));
            }

            long credited = MonthlyCredit.of(new UUID(1, account), month, accrued)
                    .map(credit -> credit.amount().cents())
                    .orElse(0L);

            assertThat(credited).isEqualTo(halfUp(expectedMicroCents, MICRO).longValueExact());
        }
    }

    @Test
    void paymentsAndReversalsNeverCreateOrLoseACent() {
        Random random = new Random(42);
        for (int round = 0; round < 500; round++) {
            UUID member = new UUID(2, round);
            List<Due> dues = new ArrayList<>();
            for (int i = 0; i < 1 + random.nextInt(8); i++) {
                YearMonth period = YearMonth.of(2027, 1 + i);
                dues.add(Due.ordinary(
                        new UUID(round, i),
                        member,
                        period,
                        MoneyCents.of(1 + random.nextInt(2_000)),
                        period.atDay(15)));
            }
            long payment = 1 + random.nextInt(10_000);
            long owed = total(dues);

            Settlement settled = SettlementPolicy.settle(new UUID(3, round), MoneyCents.of(payment), dues);
            List<Due> after = replace(dues, settled.dues());
            Settlement reversed = SettlementPolicy.reverse(settled.allocations(), after, Instant.EPOCH);

            assertThat(total(after)).isEqualTo(Math.max(0, owed - payment));
            assertThat(settled.unapplied().cents()).isEqualTo(Math.max(0, payment - owed));
            // Oldest first: nothing is paid while an older due is still open
            for (int i = 1; i < after.size(); i++) {
                if (after.get(i).outstanding().cents() < after.get(i).amount().cents()) {
                    assertThat(after.get(i - 1).isPaid()).isTrue();
                }
            }
            assertThat(replace(after, reversed.dues())).containsExactlyElementsOf(dues);
        }
    }

    private static BigInteger halfUp(BigInteger numerator, BigInteger denominator) {
        return numerator.shiftLeft(1).add(denominator).divide(denominator.shiftLeft(1));
    }

    private static long total(List<Due> dues) {
        return dues.stream().mapToLong(due -> due.outstanding().cents()).sum();
    }

    private static List<Due> replace(List<Due> dues, List<Due> changed) {
        return dues.stream()
                .map(due -> changed.stream()
                        .filter(other -> other.dueId().equals(due.dueId()))
                        .findFirst()
                        .orElse(due))
                .toList();
    }
}

package com.solidariaplus.savings.interestandcontributions.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

class MoneyAndCalendarTest {

    @Test
    void amountsAreNonNegativeCents() {
        MoneyCents ten = MoneyCents.of(10);
        assertThat(ten.plus(MoneyCents.of(5))).isEqualTo(MoneyCents.of(15));
        assertThat(ten.min(MoneyCents.of(3))).isEqualTo(MoneyCents.of(3));
        assertThat(MoneyCents.of(3).min(ten)).isEqualTo(MoneyCents.of(3));
        assertThat(ten.minus(ten).isZero()).isTrue();
        assertThatThrownBy(() -> MoneyCents.ZERO.minus(ten))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(DomainException.Code.VALIDATION_FAILED));
        assertThatThrownBy(() -> MoneyCents.of(Long.MAX_VALUE).plus(ten)).isInstanceOf(ArithmeticException.class);
    }

    @Test
    void theBusinessDayChangesAtMidnightInGuayaquil() {
        assertThat(BusinessCalendar.dateOf(Instant.parse("2027-01-01T04:59:59Z")))
                .isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(BusinessCalendar.dateOf(Instant.parse("2027-01-01T05:00:00Z")))
                .isEqualTo(LocalDate.of(2027, 1, 1));
    }

    @Test
    void aDayOrMonthClosesOnlyWhenItIsOver() {
        Instant lastEvening = Instant.parse("2028-03-01T04:00:00Z");
        Instant nextDay = Instant.parse("2028-03-01T05:00:00Z");
        YearMonth leapFebruary = YearMonth.of(2028, 2);

        assertThat(BusinessCalendar.hasClosed(leapFebruary, lastEvening)).isFalse();
        assertThat(BusinessCalendar.hasClosed(leapFebruary, nextDay)).isTrue();
        assertThat(BusinessCalendar.hasClosed(LocalDate.of(2028, 2, 29), nextDay))
                .isTrue();
    }
}

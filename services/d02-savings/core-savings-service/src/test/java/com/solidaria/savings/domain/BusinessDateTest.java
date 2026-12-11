package com.solidaria.savings.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;

class BusinessDateTest {

    @Test
    void fromUtcInstantConvertsToGuayaquilDate() {
        // 2026-12-11T10:00:00Z in Guayaquil (UTC-5) is 2026-12-11 05:00:00
        Instant instant = Instant.parse("2026-12-11T10:00:00Z");
        BusinessDate date = BusinessDate.fromUtcInstant(instant);
        assertThat(date.date().toString()).isEqualTo("2026-12-11");
    }

    @Test
    void fromUtcInstantAcrossMidnight() {
        // 2026-12-11T03:00:00Z in Guayaquil is 2026-12-10 22:00:00 (previous day)
        Instant instant = Instant.parse("2026-12-11T03:00:00Z");
        BusinessDate date = BusinessDate.fromUtcInstant(instant);
        assertThat(date.date().toString()).isEqualTo("2026-12-10");
    }

    @Test
    void endOfDayCutoffReturns235959999() {
        BusinessDate date = new BusinessDate(java.time.LocalDate.of(2026, 12, 11));
        Instant cutoff = date.endOfDayCutoff();
        ZonedDateTime expected =
                ZonedDateTime.of(2026, 12, 11, 23, 59, 59, 999_000_000, ZoneId.of("America/Guayaquil"));
        assertThat(cutoff).isEqualTo(expected.toInstant());
    }

    @Test
    void isSameOrBeforeReturnsTrueForSameDate() {
        BusinessDate date = new BusinessDate(java.time.LocalDate.of(2026, 12, 11));
        assertThat(date.isSameOrBefore(date)).isTrue();
    }

    @Test
    void isSameOrBeforeReturnsTrueForEarlierDate() {
        BusinessDate earlier = new BusinessDate(java.time.LocalDate.of(2026, 12, 10));
        BusinessDate later = new BusinessDate(java.time.LocalDate.of(2026, 12, 11));
        assertThat(earlier.isSameOrBefore(later)).isTrue();
    }

    @Test
    void isSameOrBeforeReturnsFalseForLaterDate() {
        BusinessDate later = new BusinessDate(java.time.LocalDate.of(2026, 12, 11));
        BusinessDate earlier = new BusinessDate(java.time.LocalDate.of(2026, 12, 10));
        assertThat(later.isSameOrBefore(earlier)).isFalse();
    }

    @Test
    void plusDaysAdvancesDate() {
        BusinessDate date = new BusinessDate(java.time.LocalDate.of(2026, 12, 11));
        BusinessDate plus = date.plusDays(3);
        assertThat(plus.date().toString()).isEqualTo("2026-12-14");
    }
}

package com.solidaria.savings.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Operational business date in the America/Guayaquil timezone (UTC-5).
 * Converts UTC instants into local operational dates and provides
 * end-of-day cutoff instants at 23:59:59.999.
 *
 * <p>ADR-067: Business dates are timezone-aware and use Guayaquil as the
 * operational reference.
 */
public record BusinessDate(LocalDate date) {

    private static final ZoneId GUAYAQUIL_ZONE = ZoneId.of("America/Guayaquil");

    /**
     * Converts a UTC instant into the operational business date in Guayaquil.
     *
     * @param instant the UTC instant
     * @return the corresponding business date
     */
    public static BusinessDate fromUtcInstant(Instant instant) {
        ZonedDateTime zoned = instant.atZone(GUAYAQUIL_ZONE);
        return new BusinessDate(zoned.toLocalDate());
    }

    /**
     * Returns the end-of-day cutoff instant for this business date
     * at 23:59:59.999 in Guayaquil time, converted back to UTC.
     *
     * @return the cutoff instant
     */
    public Instant endOfDayCutoff() {
        ZonedDateTime endOfDay = date.atTime(23, 59, 59, 999_000_000).atZone(GUAYAQUIL_ZONE);
        return endOfDay.toInstant();
    }

    /**
     * Checks if this date is the same or before another business date.
     *
     * @param other the other business date
     * @return true if this date is not after the other
     */
    public boolean isSameOrBefore(BusinessDate other) {
        return !date.isAfter(other.date);
    }

    /**
     * Returns a new business date advanced by the given number of days.
     *
     * @param days the number of days to add
     * @return the advanced business date
     */
    public BusinessDate plusDays(int days) {
        return new BusinessDate(date.plusDays(days));
    }

    /**
     * Returns the duration representing the eligibility freshness window.
     *
     * @param window the freshness window duration
     * @return the duration
     */
    public static Duration freshnessWindow(Duration window) {
        return window;
    }
}

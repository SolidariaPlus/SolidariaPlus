package com.solidariaplus.savings.interestandcontributions.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;

/** Business dates of the association, in America/Guayaquil (RNF-04-04). */
public final class BusinessCalendar {

    public static final ZoneId ZONE = ZoneId.of("America/Guayaquil");

    private BusinessCalendar() {}

    public static LocalDate dateOf(Instant instant) {
        return LocalDate.ofInstant(instant, ZONE);
    }

    /** True once the whole day has passed in the business time zone. */
    public static boolean hasClosed(LocalDate date, Instant now) {
        return date.isBefore(dateOf(now));
    }

    public static boolean hasClosed(YearMonth month, Instant now) {
        return hasClosed(month.atEndOfMonth(), now);
    }
}

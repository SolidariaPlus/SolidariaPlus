package com.solidariaplus.savings.interestandcontributions.domain.interest;

import java.time.LocalDate;

/** Days of the year that divide an annual rate. */
public enum DayCountBasis {
    FIXED_365,
    /** 366 in leap years, 365 otherwise. */
    ACTUAL_ACTUAL;

    public int daysInYearOf(LocalDate date) {
        return this == FIXED_365 ? 365 : date.lengthOfYear();
    }
}

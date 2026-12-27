package com.solidariaplus.tellertreasury.tellertransactions.domain.receipt;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Gap-free number per financial year; 2026 is series 001. */
public record Folio(int financialYear, long sequence) {

    private static final int FIRST_YEAR = 2026;
    private static final Pattern FORMAT = Pattern.compile("(\\d{3})-(\\d{6,})");

    public Folio {
        if (financialYear < FIRST_YEAR || sequence < 1) {
            throw DomainException.invalid("Invalid folio");
        }
    }

    public static Folio parse(String text) {
        Matcher matcher = FORMAT.matcher(text);
        if (!matcher.matches()) {
            throw DomainException.invalid("Invalid folio");
        }
        int year = FIRST_YEAR - 1 + Integer.parseInt(matcher.group(1));
        return new Folio(year, Long.parseLong(matcher.group(2)));
    }

    @Override
    public String toString() {
        return "%03d-%06d".formatted(financialYear - FIRST_YEAR + 1, sequence);
    }
}

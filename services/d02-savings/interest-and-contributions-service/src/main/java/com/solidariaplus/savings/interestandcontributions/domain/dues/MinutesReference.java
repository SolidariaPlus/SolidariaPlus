package com.solidariaplus.savings.interestandcontributions.domain.dues;

import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import java.time.LocalDate;
import java.util.regex.Pattern;

/** Minutes of the assembly that approved an extraordinary due (RF-04-07, RN-02-11). */
public record MinutesReference(String number, LocalDate date) {

    // Letters, digits, "-" and "/", with at least one digit: ASM-2026/014
    private static final Pattern NUMBER = Pattern.compile("(?=.*\\d)[A-Z0-9][A-Z0-9/-]{0,29}");

    public MinutesReference {
        if (number == null || !NUMBER.matcher(number).matches() || date == null) {
            throw new DomainException(
                    DomainException.Code.INVALID_MINUTES_REFERENCE,
                    "The number and the date of the assembly minutes are required, for example ASM-2026/014");
        }
    }

    /** An assembly cannot be cited before it met. */
    public void requireNotAfter(LocalDate today) {
        if (date.isAfter(today)) {
            throw new DomainException(
                    DomainException.Code.INVALID_MINUTES_REFERENCE, "The date of the minutes is in the future");
        }
    }
}

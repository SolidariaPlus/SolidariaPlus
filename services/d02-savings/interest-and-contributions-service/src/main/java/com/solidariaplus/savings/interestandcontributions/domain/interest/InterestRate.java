package com.solidariaplus.savings.interestandcontributions.domain.interest;

import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/** Annual rate of a product from a date on, as a fraction: 3.65 % is 0.0365. */
public record InterestRate(String productCode, BigDecimal annualRate, LocalDate effectiveFrom, Instant setAt) {

    public static final int SCALE = 6;

    public InterestRate {
        Objects.requireNonNull(effectiveFrom, "effectiveFrom");
        Objects.requireNonNull(setAt, "setAt");
        if (productCode == null || productCode.isBlank()) {
            throw new DomainException(DomainException.Code.VALIDATION_FAILED, "A rate needs a product code");
        }
        if (annualRate == null
                || annualRate.signum() < 0
                || annualRate.stripTrailingZeros().scale() > SCALE) {
            throw new DomainException(
                    DomainException.Code.VALIDATION_FAILED, "A rate is 0 or more, with at most 6 decimals");
        }
    }

    /** Identifies the rate in the accounting summary. */
    public String version() {
        return productCode + "@" + effectiveFrom;
    }
}

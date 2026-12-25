package com.solidariaplus.savings.interestandcontributions.domain.interest;

import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Legal ceiling of the rates and choice of the rate in force (RF-04-05, RN-02-08). */
public record InterestRatePolicy(BigDecimal legalMaximum) {

    public InterestRatePolicy {
        Objects.requireNonNull(legalMaximum, "legalMaximum");
    }

    public void requireAllowed(InterestRate rate) {
        if (rate.annualRate().compareTo(legalMaximum) > 0) {
            throw new DomainException(
                    DomainException.Code.RATE_ABOVE_LEGAL_MAXIMUM,
                    "The rate exceeds the legal maximum of " + legalMaximum.toPlainString());
        }
    }

    /** The latest rate of the product that already applies on the date. */
    public Optional<InterestRate> inForce(List<InterestRate> rates, String productCode, LocalDate date) {
        return rates.stream()
                .filter(rate -> rate.productCode().equals(productCode))
                .filter(rate -> !rate.effectiveFrom().isAfter(date))
                .max(Comparator.comparing(InterestRate::effectiveFrom));
    }
}

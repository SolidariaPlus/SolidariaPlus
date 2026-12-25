package com.solidariaplus.savings.interestandcontributions.application.port.in;

import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestRate;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Sets the rate of a product from a date (RF-04-05). */
public interface SetInterestRateUseCase {

    record Command(String productCode, BigDecimal annualRate, LocalDate effectiveFrom, String actor) {}

    InterestRate set(Command command);
}

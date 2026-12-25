package com.solidariaplus.savings.interestandcontributions.application.port.in;

import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestRate;
import java.util.List;

/** Rate history (RF-04-05). */
public interface ListInterestRatesUseCase {

    /** Every product when {@code productCode} is null. */
    List<InterestRate> list(String productCode);
}

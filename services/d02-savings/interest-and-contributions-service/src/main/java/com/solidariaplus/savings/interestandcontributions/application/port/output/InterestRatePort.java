package com.solidariaplus.savings.interestandcontributions.application.port.output;

import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestRate;
import java.util.List;

/** Rates by product and effective date. */
public interface InterestRatePort {

    void save(InterestRate rate);

    List<InterestRate> findByProduct(String productCode);

    List<InterestRate> findAll();
}

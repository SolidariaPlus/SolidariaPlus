package com.solidariaplus.savings.interestandcontributions.application;

import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.interest.DayCountBasis;
import java.math.BigDecimal;

/** Business parameters of MS-04, bound from configuration by the adapters. */
public record ContributionsSettings(
        String productCode,
        DayCountBasis dayCountBasis,
        BigDecimal legalMaximumRate,
        MoneyCents ordinaryDueAmount,
        int ordinaryDueDay,
        int arrearsGraceDays,
        int pageSize) {

    public ContributionsSettings {
        if (ordinaryDueDay < 1 || ordinaryDueDay > 28 || pageSize < 1 || pageSize > 500) {
            throw new IllegalArgumentException("ordinaryDueDay is 1 to 28 and pageSize 1 to 500");
        }
    }
}

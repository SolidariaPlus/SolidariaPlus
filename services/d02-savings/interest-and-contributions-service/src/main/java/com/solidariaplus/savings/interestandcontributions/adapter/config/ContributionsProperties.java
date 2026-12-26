package com.solidariaplus.savings.interestandcontributions.adapter.config;

import com.solidariaplus.savings.interestandcontributions.application.ContributionsSettings;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.interest.DayCountBasis;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Business parameters; the values of the association replace these test defaults. */
@ConfigurationProperties("solidaria.contributions")
public record ContributionsProperties(
        @DefaultValue("SAVINGS") String productCode,
        @DefaultValue("FIXED_365") DayCountBasis dayCountBasis,
        @DefaultValue("0.10") BigDecimal legalMaximumRate,
        @DefaultValue("500") long ordinaryDueCents,
        @DefaultValue("15") int ordinaryDueDay,
        @DefaultValue("5") int arrearsGraceDays,
        @DefaultValue("500") int pageSize) {

    ContributionsSettings settings() {
        return new ContributionsSettings(
                productCode,
                dayCountBasis,
                legalMaximumRate,
                MoneyCents.of(ordinaryDueCents),
                ordinaryDueDay,
                arrearsGraceDays,
                pageSize);
    }
}

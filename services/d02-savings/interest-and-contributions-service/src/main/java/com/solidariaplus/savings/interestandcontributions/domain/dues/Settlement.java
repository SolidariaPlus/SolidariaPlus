package com.solidariaplus.savings.interestandcontributions.domain.dues;

import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import java.util.List;

/** Effect of a payment or of its reversal: only the dues and allocations that changed. */
public record Settlement(List<Due> dues, List<DueSettlement> allocations, MoneyCents unapplied) {

    public Settlement {
        dues = List.copyOf(dues);
        allocations = List.copyOf(allocations);
    }
}

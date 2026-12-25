package com.solidariaplus.savings.interestandcontributions.domain.arrears;

import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import java.time.LocalDate;
import java.util.UUID;

/** Arrears flag of a member; {@code since} is the first day in arrears, null when there are none. */
public record ArrearsStatus(UUID memberId, int overdueDuesCount, MoneyCents overdueAmount, LocalDate since) {

    public static ArrearsStatus clear(UUID memberId) {
        return new ArrearsStatus(memberId, 0, MoneyCents.ZERO, null);
    }

    public boolean inArrears() {
        return since != null;
    }
}

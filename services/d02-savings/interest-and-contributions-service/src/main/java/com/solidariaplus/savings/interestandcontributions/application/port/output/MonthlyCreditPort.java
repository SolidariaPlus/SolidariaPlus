package com.solidariaplus.savings.interestandcontributions.application.port.output;

import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.interest.MonthlyCredit;
import java.time.YearMonth;
import java.util.UUID;

/** Monthly credits, unique by account and month. */
public interface MonthlyCreditPort {

    /** False when the account already has a credit for that month. */
    boolean saveIfAbsent(UUID runId, MonthlyCredit credit);

    MoneyCents totalOfMonth(YearMonth month);
}

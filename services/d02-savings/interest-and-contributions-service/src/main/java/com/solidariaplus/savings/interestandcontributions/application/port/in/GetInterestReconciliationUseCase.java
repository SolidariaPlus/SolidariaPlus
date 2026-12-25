package com.solidariaplus.savings.interestandcontributions.application.port.in;

import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestReconciliation;
import java.time.YearMonth;

/** Accrued against credited interest of a month (RF-04-13). */
public interface GetInterestReconciliationUseCase {

    InterestReconciliation reconcile(YearMonth periodMonth);
}

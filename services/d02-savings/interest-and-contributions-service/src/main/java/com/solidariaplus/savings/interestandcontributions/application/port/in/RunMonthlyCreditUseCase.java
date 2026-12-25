package com.solidariaplus.savings.interestandcontributions.application.port.in;

import com.solidariaplus.savings.interestandcontributions.domain.run.Run;
import java.time.YearMonth;

/** Credits the interest of a closed month (RF-04-03). */
public interface RunMonthlyCreditUseCase {

    Run credit(YearMonth periodMonth);
}

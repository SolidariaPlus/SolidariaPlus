package com.solidariaplus.savings.interestandcontributions.application.port.in;

import com.solidariaplus.savings.interestandcontributions.domain.run.Run;
import java.time.LocalDate;

/** Accrues the interest of a closed business date; safe to repeat (RF-04-01, RF-04-02). */
public interface RunDailyAccrualUseCase {

    Run accrue(LocalDate businessDate);
}

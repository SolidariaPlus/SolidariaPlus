package com.solidariaplus.savings.interestandcontributions.application.port.in;

import java.time.LocalDate;

/** Flags the members whose dues became overdue by the passage of time (RF-04-10). Safe to repeat. */
public interface EvaluateArrearsUseCase {

    /** Number of members that entered arrears. */
    int evaluate(LocalDate today);
}

package com.solidariaplus.savings.interestandcontributions.application.port.output;

import com.solidariaplus.savings.interestandcontributions.domain.interest.MonthlyCredit;
import java.time.Instant;

/** Sends the credit command to MS-03. */
public interface InterestCreditPort {

    void send(MonthlyCredit credit, Instant requestedAt);
}

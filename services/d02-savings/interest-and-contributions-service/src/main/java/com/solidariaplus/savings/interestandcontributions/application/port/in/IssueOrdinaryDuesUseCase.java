package com.solidariaplus.savings.interestandcontributions.application.port.in;

import com.solidariaplus.savings.interestandcontributions.domain.run.Run;
import java.time.YearMonth;

/** Issues the ordinary due of a period to every active member (RF-04-06). */
public interface IssueOrdinaryDuesUseCase {

    Run issue(YearMonth period);
}

package com.solidariaplus.savings.interestandcontributions.application.port.in;

import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.dues.MinutesReference;
import java.time.LocalDate;

/** Issues a due approved by an assembly (RF-04-07). */
public interface IssueExtraordinaryDueUseCase {

    record Command(MoneyCents amount, LocalDate dueDate, MinutesReference minutes, String actor) {}

    record Result(int issued, int alreadyIssued) {}

    Result issue(Command command);
}

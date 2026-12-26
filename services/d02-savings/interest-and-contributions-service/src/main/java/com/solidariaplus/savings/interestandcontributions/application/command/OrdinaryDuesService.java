package com.solidariaplus.savings.interestandcontributions.application.command;

import com.solidariaplus.savings.interestandcontributions.application.ContributionsSettings;
import com.solidariaplus.savings.interestandcontributions.application.port.in.IssueOrdinaryDuesUseCase;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import com.solidariaplus.savings.interestandcontributions.domain.run.Run;
import com.solidariaplus.savings.interestandcontributions.domain.run.RunType;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

/** Ordinary due of a period for every active member, without duplicates (RF-04-06). */
public class OrdinaryDuesService implements IssueOrdinaryDuesUseCase {

    private final RunExecutor runs;
    private final DueIssuer issuer;
    private final ContributionsSettings settings;

    public OrdinaryDuesService(RunExecutor runs, DueIssuer issuer, ContributionsSettings settings) {
        this.runs = runs;
        this.issuer = issuer;
        this.settings = settings;
    }

    @Override
    public Run issue(YearMonth period) {
        LocalDate dueDate = period.atDay(settings.ordinaryDueDay());
        return runs.execute(
                RunType.ORDINARY_DUES,
                period.toString(),
                run -> issuer.issue(
                        run,
                        memberId -> Due.ordinary(
                                UUID.randomUUID(), memberId, period, settings.ordinaryDueAmount(), dueDate),
                        completed -> {}));
    }
}

package com.solidariaplus.savings.interestandcontributions.application.command;

import com.solidariaplus.savings.interestandcontributions.application.ContributionsSettings;
import com.solidariaplus.savings.interestandcontributions.application.port.in.RunMonthlyCreditUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.output.AccrualPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.InterestCreditPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.MonthlyCreditPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RunMonitorPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RunPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.TransactionPort;
import com.solidariaplus.savings.interestandcontributions.domain.BusinessCalendar;
import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.interest.MonthlyCredit;
import com.solidariaplus.savings.interestandcontributions.domain.run.Run;
import com.solidariaplus.savings.interestandcontributions.domain.run.RunType;
import java.time.Clock;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Credits the accrued interest of a closed month, one command per account (RF-04-03). */
public class MonthlyCreditService implements RunMonthlyCreditUseCase {

    private final RunExecutor runs;
    private final RunPort runHistory;
    private final AccrualPort accruals;
    private final MonthlyCreditPort credits;
    private final InterestCreditPort commands;
    private final TransactionPort transactions;
    private final RunMonitorPort monitor;
    private final ContributionsSettings settings;
    private final Clock clock;

    public MonthlyCreditService(
            RunExecutor runs,
            RunPort runHistory,
            AccrualPort accruals,
            MonthlyCreditPort credits,
            InterestCreditPort commands,
            TransactionPort transactions,
            RunMonitorPort monitor,
            ContributionsSettings settings,
            Clock clock) {
        this.runs = runs;
        this.runHistory = runHistory;
        this.accruals = accruals;
        this.credits = credits;
        this.commands = commands;
        this.transactions = transactions;
        this.monitor = monitor;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public Run credit(YearMonth periodMonth) {
        if (!BusinessCalendar.hasClosed(periodMonth, clock.instant())) {
            throw new DomainException(DomainException.Code.VALIDATION_FAILED, periodMonth + " has not closed yet");
        }
        return runs.execute(RunType.MONTHLY_CREDIT, periodMonth.toString(), run -> credit(run, periodMonth));
    }

    private Run credit(Run run, YearMonth month) {
        warnAboutMissingDays(month);
        Run current = run;
        List<AccrualPort.AccountTotal> page;
        do {
            UUID after = current.checkpoint();
            page = transactions.inTransaction(() -> accruals.monthlyTotals(month, after, settings.pageSize()));
            if (!page.isEmpty()) {
                current = send(current, month, page);
            }
        } while (page.size() == settings.pageSize());
        Run last = current;
        return transactions.inTransaction(() -> runs.complete(last));
    }

    /** The command is sent before the commit: a retry sends the same command id, which MS-03 credits once. */
    private Run send(Run run, YearMonth month, List<AccrualPort.AccountTotal> page) {
        return transactions.inTransaction(() -> {
            long sent = 0;
            for (AccrualPort.AccountTotal total : page) {
                Optional<MonthlyCredit> credit = MonthlyCredit.of(total.accountId(), month, total.accruedCents())
                        .filter(value -> credits.saveIfAbsent(run.runId(), value));
                if (credit.isPresent()) {
                    commands.send(credit.get(), clock.instant());
                    sent++;
                }
            }
            return runs.advance(run, page.getLast().accountId(), sent);
        });
    }

    private void warnAboutMissingDays(YearMonth month) {
        long missing = transactions.inTransaction(() -> month.atDay(1)
                .datesUntil(month.atEndOfMonth().plusDays(1))
                .filter(day -> runHistory
                        .find(RunType.DAILY_ACCRUAL, day.toString())
                        .filter(Run::isCompleted)
                        .isEmpty())
                .count());
        if (missing > 0) {
            monitor.warning("The credit of " + month + " runs with " + missing + " days without accrual");
        }
    }
}

package com.solidariaplus.savings.interestandcontributions.application.command;

import com.solidariaplus.savings.interestandcontributions.application.ContributionsSettings;
import com.solidariaplus.savings.interestandcontributions.application.port.in.RunDailyAccrualUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.output.AccrualPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.ClosingBalancePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.InterestRatePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.OutboxPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.TransactionPort;
import com.solidariaplus.savings.interestandcontributions.domain.BusinessCalendar;
import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.event.DomainEvent;
import com.solidariaplus.savings.interestandcontributions.domain.interest.AccrualCalculator;
import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestRate;
import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestRatePolicy;
import com.solidariaplus.savings.interestandcontributions.domain.run.Run;
import com.solidariaplus.savings.interestandcontributions.domain.run.RunType;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/** Daily accrual by pages of closing balances, with one summary per date (RF-04-01, 02, 04, 14). */
public class DailyAccrualService implements RunDailyAccrualUseCase {

    private final RunExecutor runs;
    private final ClosingBalancePort balances;
    private final AccrualPort accruals;
    private final InterestRatePort rates;
    private final OutboxPort outbox;
    private final TransactionPort transactions;
    private final ContributionsSettings settings;
    private final Clock clock;

    public DailyAccrualService(
            RunExecutor runs,
            ClosingBalancePort balances,
            AccrualPort accruals,
            InterestRatePort rates,
            OutboxPort outbox,
            TransactionPort transactions,
            ContributionsSettings settings,
            Clock clock) {
        this.runs = runs;
        this.balances = balances;
        this.accruals = accruals;
        this.rates = rates;
        this.outbox = outbox;
        this.transactions = transactions;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public Run accrue(LocalDate businessDate) {
        if (!BusinessCalendar.hasClosed(businessDate, clock.instant())) {
            throw new DomainException(DomainException.Code.VALIDATION_FAILED, businessDate + " has not closed yet");
        }
        return runs.execute(RunType.DAILY_ACCRUAL, businessDate.toString(), run -> accrue(run, businessDate));
    }

    private Run accrue(Run run, LocalDate date) {
        InterestRate rate = new InterestRatePolicy(settings.legalMaximumRate())
                .inForce(
                        transactions.inTransaction(() -> rates.findByProduct(settings.productCode())),
                        settings.productCode(),
                        date)
                .orElseThrow(() -> new DomainException(
                        DomainException.Code.RATE_NOT_CONFIGURED, "No interest rate is in force on " + date));
        AccrualCalculator calculator = new AccrualCalculator(settings.dayCountBasis());
        Run current = run;
        String token = run.checkpoint() == null ? null : run.checkpoint().toString();
        do {
            ClosingBalancePort.Page page = balances.page(date, token, settings.pageSize());
            current = save(current, page, date, rate, calculator);
            token = page.nextPageToken();
        } while (token != null);
        return finish(current, date, rate);
    }

    private Run save(
            Run run, ClosingBalancePort.Page page, LocalDate date, InterestRate rate, AccrualCalculator calculator) {
        if (page.balances().isEmpty()) {
            return run;
        }
        return transactions.inTransaction(() -> {
            long saved = page.balances().stream()
                    .filter(balance -> accruals.saveIfAbsent(
                            run.runId(), calculator.accrue(balance.accountId(), date, balance.balance(), rate)))
                    .count();
            return runs.advance(run, page.balances().getLast().accountId(), saved);
        });
    }

    private Run finish(Run run, LocalDate date, InterestRate rate) {
        return transactions.inTransaction(() -> {
            AccrualPort.Total total = accruals.totalOfDate(date);
            outbox.publish(List.of(new DomainEvent.DailyAccrualSummary(
                    date,
                    run.runId(),
                    rate.productCode(),
                    total.accruedCents().setScale(0, RoundingMode.HALF_UP).longValueExact(),
                    total.accountsCount(),
                    rate.version())));
            return runs.complete(run);
        });
    }
}

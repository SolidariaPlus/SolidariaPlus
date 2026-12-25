package com.solidariaplus.savings.interestandcontributions.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.savings.interestandcontributions.application.command.DailyAccrualService;
import com.solidariaplus.savings.interestandcontributions.application.command.MonthlyCreditService;
import com.solidariaplus.savings.interestandcontributions.application.command.SetInterestRateService;
import com.solidariaplus.savings.interestandcontributions.application.port.in.SetInterestRateUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.output.ClosingBalancePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.OutboxPort;
import com.solidariaplus.savings.interestandcontributions.application.query.InterestReconciliationService;
import com.solidariaplus.savings.interestandcontributions.application.query.ListInterestRatesService;
import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.event.DomainEvent;
import com.solidariaplus.savings.interestandcontributions.domain.run.Run;
import com.solidariaplus.savings.interestandcontributions.domain.run.RunStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InterestUseCasesTest extends UseCaseFixture {

    private static final LocalDate DAY = LocalDate.of(2027, 1, 31);

    private final SetInterestRateService setRate =
            new SetInterestRateService(ports.ratePort, ports.transactions, settings, ports.audit, clock);
    private DailyAccrualService accrual = accrualWith(ports.outbox);
    private final MonthlyCreditService credit = new MonthlyCreditService(
            runs,
            ports.runPort,
            ports.accrualPort,
            ports.creditPort,
            ports.creditCommands,
            ports.transactions,
            ports.monitor,
            settings,
            clock);

    private DailyAccrualService accrualWith(OutboxPort outbox) {
        return new DailyAccrualService(
                runs,
                ports.closingBalances,
                ports.accrualPort,
                ports.ratePort,
                outbox,
                ports.transactions,
                settings,
                clock);
    }

    private static UUID account(int number) {
        return new UUID(0, number);
    }

    private void rate(String annual) {
        setRate.set(new SetInterestRateUseCase.Command(
                "SAVINGS", new BigDecimal(annual), LocalDate.of(2027, 1, 1), "board-1"));
    }

    @BeforeEach
    void fiveAccounts() {
        for (int i = 1; i <= 5; i++) {
            ports.balances.put(
                    account(i),
                    new ClosingBalancePort.ClosingBalance(account(i), UUID.randomUUID(), MoneyCents.of(100_000)));
        }
    }

    @Test
    void accruesEveryPageAndPublishesOneSummary() {
        rate("0.0365");

        Run run = accrual.accrue(DAY);

        assertThat(run.status()).isEqualTo(RunStatus.COMPLETED);
        assertThat(run.processed()).isEqualTo(5);
        assertThat(ports.accruals).hasSize(5);
        assertThat(ports.events())
                .containsExactly(
                        new DomainEvent.DailyAccrualSummary(DAY, run.runId(), "SAVINGS", 50, 5, "SAVINGS@2027-01-01"));
    }

    @Test
    void aRepeatedDateHasNoEffectAndIsRecorded() {
        rate("0.0365");
        Run first = accrual.accrue(DAY);

        Run second = accrual.accrue(DAY);

        assertThat(second).isEqualTo(first);
        assertThat(ports.accruals).hasSize(5);
        assertThat(ports.events()).hasSize(1);
        assertThat(ports.audits()).last().satisfies(a -> assertThat(a.action()).isEqualTo("DAILY_ACCRUAL_NO_EFFECT"));
        assertThat(ports.monitored).last().isEqualTo("no effect DAILY_ACCRUAL");
    }

    @Test
    void anInterruptedRunResumesFromItsCheckpoint() {
        rate("0.0365");
        ports.failAfter = account(2).toString();

        assertThatThrownBy(() -> accrual.accrue(DAY)).hasMessageContaining("MS-03");
        assertThat(ports.accruals).hasSize(2);
        assertThat(ports.events()).isEmpty();
        assertThat(ports.monitored).containsExactly("failed DAILY_ACCRUAL");

        ports.pageTokens.clear();
        Run resumed = accrual.accrue(DAY);

        assertThat(ports.pageTokens).first().isEqualTo(account(2).toString());
        assertThat(resumed.processed()).isEqualTo(5);
        assertThat(resumed.failed()).isEqualTo(1);
        assertThat(ports.events()).singleElement();
    }

    @Test
    void theRunIsNotCompletedWhenItsSummaryCannotBeStored() {
        rate("0.0365");
        accrual = accrualWith(events -> {
            throw new IllegalStateException("outbox down");
        });

        assertThatThrownBy(() -> accrual.accrue(DAY)).hasMessage("outbox down");

        assertThat(accrualWith(ports.outbox).accrue(DAY).status()).isEqualTo(RunStatus.COMPLETED);
        assertThat(ports.events()).hasSize(1);
    }

    @Test
    void needsAClosedDateAndARateInForce() {
        assertThatThrownBy(() -> accrual.accrue(LocalDate.of(2027, 2, 10))).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> accrual.accrue(DAY))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(DomainException.Code.RATE_NOT_CONFIGURED));
    }

    @Test
    void creditsEachAccountOnceAndReconciles() {
        rate("0.0365");
        accrual.accrue(DAY);
        YearMonth january = YearMonth.of(2027, 1);

        Run first = credit.credit(january);
        credit.credit(january);

        assertThat(first.processed()).isEqualTo(5);
        assertThat(ports.commands)
                .hasSize(5)
                .allSatisfy(c -> assertThat(c.amount()).isEqualTo(MoneyCents.of(10)));
        assertThat(ports.monitored).anyMatch(m -> m.contains("30 days without accrual"));
        assertThat(new InterestReconciliationService(ports.accrualPort, ports.creditPort, ports.transactions)
                        .reconcile(january)
                        .withinTolerance())
                .isTrue();
        assertThatThrownBy(() -> credit.credit(YearMonth.of(2027, 2))).isInstanceOf(DomainException.class);
    }

    @Test
    void rejectsARateAboveTheCeilingAndListsTheOthers() {
        rate("0.05");

        assertThatThrownBy(() -> rate("0.11")).hasMessageContaining("0.10");

        ListInterestRatesService list = new ListInterestRatesService(ports.ratePort, ports.transactions);
        assertThat(list.list(null)).hasSize(1);
        assertThat(list.list("TERM")).isEmpty();
        assertThat(ports.audits()).singleElement().satisfies(a -> {
            assertThat(a.actor()).isEqualTo("board-1");
            assertThat(a.actorRole()).isEqualTo("BOARD");
        });
    }
}

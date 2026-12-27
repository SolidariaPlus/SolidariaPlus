package com.solidariaplus.tellertreasury.tellertransactions.application.command;

import com.solidariaplus.tellertreasury.tellertransactions.application.TellerSettings;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ResolveUncertainUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SavingsAccountPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SavingsAccountPort.Outcome;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort.ResolverOutcome;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.UnitOfWorkPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/** Run periodically: settles uncertain intents and resumes stalled reversals (RF-08-05, ADR-023). */
public final class UncertainTransactionResolver implements ResolveUncertainUseCase {

    private final UnitOfWorkPort unitOfWork;
    private final TransactionPort transactions;
    private final SavingsAccountPort savings;
    private final TransactionSettlement settlement;
    private final ReversalSaga saga;
    private final TellerSettings settings;
    private final Clock clock;

    public UncertainTransactionResolver(
            UnitOfWorkPort unitOfWork,
            TransactionPort transactions,
            SavingsAccountPort savings,
            TransactionSettlement settlement,
            ReversalSaga saga,
            TellerSettings settings,
            Clock clock) {
        this.unitOfWork = unitOfWork;
        this.transactions = transactions;
        this.savings = savings;
        this.settlement = settlement;
        this.saga = saga;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public void resolve() {
        Instant cutoff = clock.instant().minus(settings.pendingTimeout());
        RuntimeException failure = null;
        for (Transaction transaction : transactions.findUncertain(cutoff, settings.resolverBatch())) {
            try {
                resolve(transaction);
            } catch (RuntimeException e) {
                // One failing transaction must not stop the rest
                failure = e;
            }
        }
        saga.resumeStalled(settings.resolverBatch());
        if (failure != null) {
            throw failure;
        }
    }

    private void resolve(Transaction transaction) {
        Optional<Outcome> answer =
                SavingsMovements.of(transaction).map(movement -> SavingsMovements.resolve(savings, movement));
        answer.ifPresent(outcome ->
                unitOfWork.run(() -> transactions.recordResolverAttempt(transaction.id(), attemptOf(outcome))));
        settlement.settle(transaction.id(), answer);
    }

    private static ResolverOutcome attemptOf(Outcome outcome) {
        return switch (outcome) {
            case Outcome.Recorded recorded -> ResolverOutcome.RECORDED;
            case Outcome.Rejected rejected -> ResolverOutcome.REJECTED;
            case Outcome.NoAnswer noAnswer -> ResolverOutcome.NO_ANSWER;
            case Outcome.NotFound notFound -> ResolverOutcome.NO_ANSWER;
        };
    }
}

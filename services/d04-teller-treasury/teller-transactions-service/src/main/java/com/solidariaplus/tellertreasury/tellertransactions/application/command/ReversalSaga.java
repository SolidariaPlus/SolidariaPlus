package com.solidariaplus.tellertreasury.tellertransactions.application.command;

import com.solidariaplus.tellertreasury.tellertransactions.application.TellerSettings;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.OutboxPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ReversalPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SavingsAccountPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SavingsAccountPort.Outcome;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort.ResolverOutcome;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.UnitOfWorkPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.event.DomainEvent;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.CompensationStep;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.ReversalStatus;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Ledger;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * Orchestrates the compensations. The savings movement goes first: nothing else is undone while it
 * has not succeeded (RF-08-12).
 */
public final class ReversalSaga {

    private static final String NO_ANSWER = "DEPENDENCY_UNAVAILABLE";

    private final UnitOfWorkPort unitOfWork;
    private final TransactionPort transactions;
    private final ReversalPort reversals;
    private final SavingsAccountPort savings;
    private final ReceiptIssuer receipts;
    private final OutboxPort outbox;
    private final TellerSettings settings;
    private final Clock clock;

    public ReversalSaga(
            UnitOfWorkPort unitOfWork,
            TransactionPort transactions,
            ReversalPort reversals,
            SavingsAccountPort savings,
            ReceiptIssuer receipts,
            OutboxPort outbox,
            TellerSettings settings,
            Clock clock) {
        this.unitOfWork = unitOfWork;
        this.transactions = transactions;
        this.reversals = reversals;
        this.savings = savings;
        this.receipts = receipts;
        this.outbox = outbox;
        this.settings = settings;
        this.clock = clock;
    }

    /** Runs what can be run now; safe to repeat. */
    Reversal advance(ReversalId id) {
        Reversal reversal = reversals.findById(id).orElseThrow();
        if (!awaitsSavings(reversal)) {
            return reversal;
        }
        Transaction compensation = compensationOf(reversal);
        Outcome outcome = SavingsMovements.resolve(
                savings, SavingsMovements.of(compensation).orElseThrow());
        return unitOfWork.execute(() -> apply(id, outcome));
    }

    void resumeStalled(int limit) {
        reversals.findAwaitingSavings(limit).forEach(reversal -> advance(reversal.id()));
    }

    /** First dispatch of a reversal that has no savings movement. */
    void dispatchPayments(Reversal reversal) {
        Transaction original = transactions.findById(reversal.transactionId()).orElseThrow();
        outbox.publish(PaymentEvents.reversed(reversal.id(), original, clock.instant()));
    }

    /** Call it inside a unit of work after a step result. */
    void conclude(Reversal reversal, ReversalStatus previous, String errorCode) {
        reversals.save(reversal);
        if (previous != ReversalStatus.IN_PROGRESS) {
            return;
        }
        if (reversal.status() == ReversalStatus.COMPLETED) {
            complete(reversal);
        }
        if (reversal.status() == ReversalStatus.FAILED) {
            fail(reversal, errorCode);
        }
    }

    private Reversal apply(ReversalId id, Outcome outcome) {
        Reversal reversal = reversals.lockById(id).orElseThrow();
        if (!awaitsSavings(reversal)) {
            return reversal;
        }
        Transaction compensation = compensationOf(reversal);
        UUID item = savingsItem(transactions.findById(reversal.transactionId()).orElseThrow());
        ReversalStatus previous = reversal.status();
        switch (outcome) {
            case Outcome.Recorded recorded -> {
                transactions.recordResolverAttempt(compensation.id(), ResolverOutcome.RECORDED);
                compensation.recordMovement(recorded.movementId());
                transactions.save(compensation);
                reversal.completeStep(CompensationStep.SAVINGS_MOVEMENT, item, clock.instant());
                dispatchPayments(reversal);
                conclude(reversal, previous, null);
            }
            case Outcome.Rejected rejected -> {
                transactions.recordResolverAttempt(compensation.id(), ResolverOutcome.REJECTED);
                reversal.failStep(CompensationStep.SAVINGS_MOVEMENT, item);
                conclude(reversal, previous, rejected.errorCode());
            }
            case Outcome.NoAnswer noAnswer -> giveUpIfExhausted(reversal, compensation, item);
            case Outcome.NotFound notFound -> giveUpIfExhausted(reversal, compensation, item);
        }
        return reversal;
    }

    private void giveUpIfExhausted(Reversal reversal, Transaction compensation, UUID item) {
        transactions.recordResolverAttempt(compensation.id(), ResolverOutcome.NO_ANSWER);
        if (transactions.countResolverAttempts(compensation.id()) >= settings.compensationAttempts()) {
            ReversalStatus previous = reversal.status();
            reversal.failStep(CompensationStep.SAVINGS_MOVEMENT, item);
            conclude(reversal, previous, NO_ANSWER);
        }
    }

    private void complete(Reversal reversal) {
        Transaction original = transactions.lockById(reversal.transactionId()).orElseThrow();
        Transaction compensation = compensationOf(reversal);
        original.markReversed();
        receipts.issue(compensation);
        transactions.save(original);
        transactions.save(compensation);
        outbox.publish(List.of(
                new DomainEvent.CashTransactionRecorded(compensation),
                new DomainEvent.ReversalCompleted(
                        reversal.id(),
                        original.id(),
                        reversal.requester(),
                        reversal.completedAt().orElseThrow())));
    }

    private void fail(Reversal reversal, String errorCode) {
        Transaction compensation = compensationOf(reversal);
        compensation.fail();
        transactions.save(compensation);
        outbox.publish(List.of(new DomainEvent.ReversalFailed(
                reversal.id(),
                reversal.transactionId(),
                reversal.failedStep().orElseThrow(),
                errorCode,
                reversal.requester(),
                clock.instant())));
    }

    private Transaction compensationOf(Reversal reversal) {
        return transactions.findReversalOf(reversal.transactionId()).orElseThrow();
    }

    private static boolean awaitsSavings(Reversal reversal) {
        return reversal.status() == ReversalStatus.IN_PROGRESS && reversal.awaits(CompensationStep.SAVINGS_MOVEMENT);
    }

    private static UUID savingsItem(Transaction original) {
        return original.items().items().stream()
                .filter(item -> item.purpose().ledger() == Ledger.SAVINGS)
                .findFirst()
                .orElseThrow()
                .itemId();
    }
}

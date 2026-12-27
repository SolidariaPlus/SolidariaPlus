package com.solidariaplus.tellertreasury.tellertransactions.application.command;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.OutboxPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SavingsAccountPort.Outcome;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.UnitOfWorkPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.util.Optional;

/** Applies the answer of MS-03 to an intent, exactly once. */
public final class TransactionSettlement {

    private final UnitOfWorkPort unitOfWork;
    private final TransactionPort transactions;
    private final ReceiptIssuer receipts;
    private final OutboxPort outbox;

    public TransactionSettlement(
            UnitOfWorkPort unitOfWork, TransactionPort transactions, ReceiptIssuer receipts, OutboxPort outbox) {
        this.unitOfWork = unitOfWork;
        this.transactions = transactions;
        this.receipts = receipts;
        this.outbox = outbox;
    }

    /** An empty answer means that the operation has no savings movement. */
    Transaction settle(TransactionId id, Optional<Outcome> answer) {
        return unitOfWork.execute(() -> {
            Transaction transaction = transactions.lockById(id).orElseThrow();
            if (transaction.isSettled()) {
                return transaction;
            }
            answer.ifPresentOrElse(outcome -> apply(transaction, outcome), () -> complete(transaction));
            transactions.save(transaction);
            return transaction;
        });
    }

    private void apply(Transaction transaction, Outcome outcome) {
        switch (outcome) {
            case Outcome.Recorded recorded -> {
                transaction.recordMovement(recorded.movementId());
                complete(transaction);
            }
            case Outcome.Rejected rejected -> transaction.fail();
            case Outcome.NoAnswer noAnswer -> transaction.markUnresolved();
            case Outcome.NotFound notFound -> transaction.markUnresolved();
        }
    }

    private void complete(Transaction transaction) {
        receipts.issue(transaction);
        outbox.publish(PaymentEvents.received(transaction));
    }
}

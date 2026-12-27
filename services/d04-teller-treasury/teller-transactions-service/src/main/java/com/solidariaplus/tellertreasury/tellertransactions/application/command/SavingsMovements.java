package com.solidariaplus.tellertreasury.tellertransactions.application.command;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SavingsAccountPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Ledger;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.util.Optional;

/** The MS-03 movement of a transaction; only its savings item moves the account. */
final class SavingsMovements {

    private SavingsMovements() {}

    static Optional<SavingsAccountPort.Movement> of(Transaction transaction) {
        return transaction.items().items().stream()
                .filter(item -> item.purpose().ledger() == Ledger.SAVINGS)
                .findFirst()
                .map(item -> new SavingsAccountPort.Movement(
                        transaction.idempotencyKey(),
                        transaction.origin().memberId(),
                        transaction.direction(),
                        item.amount()));
    }

    /** Asks first, so that a movement already applied is never sent again. */
    static SavingsAccountPort.Outcome resolve(SavingsAccountPort savings, SavingsAccountPort.Movement movement) {
        SavingsAccountPort.Outcome known = savings.findByIdempotencyKey(movement.idempotencyKey());
        return known instanceof SavingsAccountPort.Outcome.NotFound ? savings.record(movement) : known;
    }
}

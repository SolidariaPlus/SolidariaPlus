package com.solidariaplus.tellertreasury.tellertransactions.application.command;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RecordCollectionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RecordDepositUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionItems;

/** Never depends on MS-04 or MS-07: their amounts are for display only. */
public final class CollectionService implements RecordCollectionUseCase, RecordDepositUseCase {

    private final CashOperationRecorder recorder;

    public CollectionService(CashOperationRecorder recorder) {
        this.recorder = recorder;
    }

    @Override
    public Transaction deposit(Command command) {
        if (command.items().size() != 1 || command.items().getFirst().purpose() != Purpose.SAVINGS_DEPOSIT) {
            throw DomainException.invalid("A deposit has one savings deposit item");
        }
        return record(command);
    }

    @Override
    public Transaction record(Command command) {
        TransactionItems items = TransactionItems.collection(command.items(), command.cashReceived());
        CashOperationRecorder.Request request = new CashOperationRecorder.Request(
                command.idempotencyKey(), command.teller(), command.memberId(), items, null);
        return recorder.record(request, session -> {});
    }
}

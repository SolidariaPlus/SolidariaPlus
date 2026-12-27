package com.solidariaplus.tellertreasury.tellertransactions.domain.session;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Direction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionKind;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionStatus;

/** The cash of {@code count} transactions of one kind, direction and status. */
public record CashFlow(
        TransactionKind kind, Direction direction, TransactionStatus status, MoneyCents total, int count) {

    public static CashFlow of(Transaction transaction) {
        return new CashFlow(transaction.kind(), transaction.direction(), transaction.status(), transaction.total(), 1);
    }
}

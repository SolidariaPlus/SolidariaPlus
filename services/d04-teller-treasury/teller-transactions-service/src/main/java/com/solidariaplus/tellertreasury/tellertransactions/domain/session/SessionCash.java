package com.solidariaplus.tellertreasury.tellertransactions.domain.session;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Direction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionKind;
import java.util.List;
import java.util.function.Predicate;

/** Cash of one session, derived from its transactions. */
public final class SessionCash {

    private final MoneyCents openingCash;
    private final List<Transaction> transactions;

    private SessionCash(MoneyCents openingCash, List<Transaction> transactions) {
        this.openingCash = openingCash;
        this.transactions = List.copyOf(transactions);
    }

    public static SessionCash of(MoneyCents openingCash, List<Transaction> transactions) {
        return new SessionCash(openingCash, transactions);
    }

    /** Unsettled withdrawals are reserved; unsettled deposits do not count yet. */
    public MoneyCents available() {
        long reserved = sum(t -> !t.isSettled() && t.direction() == Direction.OUT);
        return new MoneyCents(openingCash.value() + net() - reserved);
    }

    public void ensureCanPayOut(MoneyCents amount) {
        if (amount.isGreaterThan(available())) {
            throw new DomainException(
                    DomainException.Code.TELLER_SESSION_CASH_INSUFFICIENT, "Insufficient cash in the session");
        }
    }

    public void ensureClosable() {
        if (unsettled() > 0) {
            throw new DomainException(
                    DomainException.Code.TELLER_OPERATION_UNRESOLVED,
                    "The session has operations that are not resolved");
        }
    }

    public SessionCashSummary summary() {
        int moved = (int) transactions.stream().filter(Transaction::movedCash).count();
        return new SessionCashSummary(
                sum(t -> isOperation(t) && t.direction() == Direction.IN && t.movedCash()),
                sum(t -> isOperation(t) && t.direction() == Direction.OUT && t.movedCash()),
                sum(t -> !isOperation(t) && t.movedCash()),
                net(),
                moved,
                unsettled());
    }

    private long net() {
        return sum(t -> t.movedCash() && t.direction() == Direction.IN)
                - sum(t -> t.movedCash() && t.direction() == Direction.OUT);
    }

    private int unsettled() {
        return (int) transactions.stream().filter(t -> !t.isSettled()).count();
    }

    private long sum(Predicate<Transaction> filter) {
        return transactions.stream()
                .filter(filter)
                .mapToLong(t -> t.total().value())
                .sum();
    }

    private static boolean isOperation(Transaction transaction) {
        return transaction.kind() == TransactionKind.OPERATION;
    }
}

package com.solidariaplus.tellertreasury.tellertransactions.domain.session;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Direction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionKind;
import java.util.List;
import java.util.function.Predicate;

/** Cash of one session, derived from the flows of its transactions. */
public final class SessionCash {

    private final MoneyCents openingCash;
    private final List<CashFlow> flows;

    private SessionCash(MoneyCents openingCash, List<CashFlow> flows) {
        this.openingCash = openingCash;
        this.flows = List.copyOf(flows);
    }

    public static SessionCash of(MoneyCents openingCash, List<CashFlow> flows) {
        return new SessionCash(openingCash, flows);
    }

    /** Unsettled withdrawals are reserved; unsettled deposits do not count yet. */
    public MoneyCents available() {
        long reserved = sum(f -> !f.status().isSettled() && f.direction() == Direction.OUT);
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
        int moved = count(f -> f.status().movedCash());
        return new SessionCashSummary(
                sum(f -> isOperation(f)
                        && f.direction() == Direction.IN
                        && f.status().movedCash()),
                sum(f -> isOperation(f)
                        && f.direction() == Direction.OUT
                        && f.status().movedCash()),
                sum(f -> !isOperation(f) && f.status().movedCash()),
                net(),
                moved,
                unsettled());
    }

    private long net() {
        return sum(f -> f.status().movedCash() && f.direction() == Direction.IN)
                - sum(f -> f.status().movedCash() && f.direction() == Direction.OUT);
    }

    private int unsettled() {
        return count(f -> !f.status().isSettled());
    }

    private long sum(Predicate<CashFlow> filter) {
        return flows.stream().filter(filter).mapToLong(f -> f.total().value()).sum();
    }

    private int count(Predicate<CashFlow> filter) {
        return flows.stream().filter(filter).mapToInt(CashFlow::count).sum();
    }

    private static boolean isOperation(CashFlow flow) {
        return flow.kind() == TransactionKind.OPERATION;
    }
}

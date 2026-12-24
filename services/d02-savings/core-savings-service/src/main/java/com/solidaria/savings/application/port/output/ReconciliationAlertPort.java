package com.solidaria.savings.application.port.output;

import java.util.List;

/** Raises the critical alert of a failed daily reconciliation (RNF-03-05). */
public interface ReconciliationAlertPort {

    /** @param mismatchedAccounts accounts whose projection differs from their ledger */
    void criticalMismatch(List<String> mismatchedAccounts);

    /** The balances do not add up to the total deposits control. */
    void criticalTotalMismatch(long sumOfBalancesCents, long controlTotalCents);
}

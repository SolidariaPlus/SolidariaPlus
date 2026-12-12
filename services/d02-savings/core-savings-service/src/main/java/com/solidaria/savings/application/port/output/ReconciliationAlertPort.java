package com.solidaria.savings.application.port.output;

import java.util.List;

/** Raises the critical alert of a failed daily reconciliation (RNF-03-05). */
public interface ReconciliationAlertPort {

    /**
     * @param controlTotalCents the value of {@code total_deposits_control}
     * @param ledgerTotalCents the sum of the account balances
     * @param mismatchedAccounts accounts whose projection differs from their ledger
     */
    void criticalMismatch(long controlTotalCents, long ledgerTotalCents, List<String> mismatchedAccounts);
}

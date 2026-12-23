package com.solidaria.savings.application.port.output;

/** Global ledger of all deposits, the base of the N-03 cap and of the daily reconciliation (ADR-010). */
public interface TotalDepositsControlPort {

    /** Takes the row lock (SELECT ... FOR UPDATE) and returns the total. Must run inside a transaction. */
    long lockAndGetTotalCents();

    long totalCents();

    /** Adds {@code deltaCents} (negative for a debit) to the total, in the caller's transaction. */
    void add(long deltaCents);
}

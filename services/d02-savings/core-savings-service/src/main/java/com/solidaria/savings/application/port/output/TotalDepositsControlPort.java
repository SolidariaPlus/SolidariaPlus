package com.solidaria.savings.application.port.output;

import com.solidaria.savings.domain.MoneyCents;

public interface TotalDepositsControlPort {

    /**
     * Reads the global total locking the single control row (SELECT ... FOR UPDATE, ADR-010), so that the N-03
     * cap is checked and updated atomically. Must run inside a transaction.
     */
    MoneyCents readTotalDepositsCents(String memberId);

    void adjustTotal(String memberId, MoneyCents delta);

    /** Current total without taking the lock, for reports and the reconciliation. */
    MoneyCents currentTotal();
}

package com.solidaria.savings.domain.service;

import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.SavingsAccount;

/**
 * Verifies aggregate balance parity during daily reconciliation.
 * Ensures that balanceCents equals availableCents plus heldCents.
 *
 * <p>RNF-03-05: Verifies aggregate balance parity.
 */
public class DailyReconciliationEvaluator {

    /**
     * Verifies that the account's balance equals the sum of available and held amounts.
     *
     * @param account          the savings account to verify
     * @param expectedBalance  the expected balance from the ledger
     * @return true if the account is in parity (balanced)
     * @throws NullPointerException if account or expectedBalance is null
     */
    public boolean verifyParity(SavingsAccount account, MoneyCents expectedBalance) {
        if (account == null) {
            throw new NullPointerException("Account must not be null");
        }
        if (expectedBalance == null) {
            throw new NullPointerException("Expected balance must not be null");
        }

        MoneyCents computedAvailablePlusHeld = account.getAvailableCents().add(account.getHeldCents());

        return account.getBalanceCents().compareTo(expectedBalance) == 0
                && computedAvailablePlusHeld.compareTo(expectedBalance) == 0;
    }
}

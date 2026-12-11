package com.solidaria.savings.domain.exception;

import com.solidaria.savings.domain.MoneyCents;

/**
 * Thrown when a state transition would result in a negative balance.
 * RNF-03-06: Balance must never be negative.
 */
public class NegativeBalanceException extends DomainException {

    public NegativeBalanceException(MoneyCents resultingBalance) {
        super("NEGATIVE_BALANCE", "Resulting balance " + resultingBalance.toMajorUnitsString() + " would be negative");
    }
}

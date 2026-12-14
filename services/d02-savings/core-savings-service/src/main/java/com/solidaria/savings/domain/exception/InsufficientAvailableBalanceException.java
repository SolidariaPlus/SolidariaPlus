package com.solidaria.savings.domain.exception;

import com.solidaria.savings.domain.MoneyCents;

/**
 * Thrown when the amount of a debit or hold is larger than the available balance (balance minus holds).
 * RN-02-06.
 */
public class InsufficientAvailableBalanceException extends DomainException {

    public InsufficientAvailableBalanceException(MoneyCents available, MoneyCents requested) {
        super(
                "INSUFFICIENT_AVAILABLE_BALANCE",
                "Available balance " + available.toMajorUnitsString() + " is below the requested amount "
                        + requested.toMajorUnitsString());
    }
}

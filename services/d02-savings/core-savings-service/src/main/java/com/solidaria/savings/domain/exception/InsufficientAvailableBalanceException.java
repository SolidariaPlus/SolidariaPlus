package com.solidaria.savings.domain.exception;

import com.solidaria.savings.domain.MoneyCents;

/**
 * Thrown when a debit would leave the account below the minimum available balance.
 * RN-02-06: Available balance must respect minimum balance on debits.
 */
public class InsufficientAvailableBalanceException extends DomainException {

    public InsufficientAvailableBalanceException(MoneyCents available, MoneyCents minBalance) {
        super(
                "INSUFFICIENT_AVAILABLE_BALANCE",
                "Available balance " + available.toMajorUnitsString() + " is below minimum balance "
                        + minBalance.toMajorUnitsString());
    }
}

package com.solidariaplus.tellertreasury.tellertransactions.domain.transaction;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import java.util.UUID;

/** {@code itemId} is the paymentId of contribution and loan payments. */
public record TransactionItem(UUID itemId, Purpose purpose, MoneyCents amount, UUID loanId) {

    public TransactionItem {
        if (amount.equals(MoneyCents.ZERO)) {
            throw DomainException.invalid("An item needs a positive amount");
        }
        if (purpose.isLoan() != (loanId != null)) {
            throw DomainException.invalid("A loan is required for loan purposes only");
        }
    }
}

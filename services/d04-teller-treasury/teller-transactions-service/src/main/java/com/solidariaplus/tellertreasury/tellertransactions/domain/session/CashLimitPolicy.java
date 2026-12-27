package com.solidariaplus.tellertreasury.tellertransactions.domain.session;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;

public record CashLimitPolicy(MoneyCents singleOperationLimit) {

    public void ensureWithinLimit(MoneyCents amount) {
        if (amount.isGreaterThan(singleOperationLimit)) {
            throw new DomainException(
                    DomainException.Code.TELLER_SINGLE_OPERATION_LIMIT_EXCEEDED,
                    "The amount is above the single-operation limit");
        }
    }
}

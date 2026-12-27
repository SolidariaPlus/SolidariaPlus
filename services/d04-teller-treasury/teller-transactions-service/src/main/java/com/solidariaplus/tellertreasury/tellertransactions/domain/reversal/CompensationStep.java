package com.solidariaplus.tellertreasury.tellertransactions.domain.reversal;

import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Ledger;

public enum CompensationStep {
    SAVINGS_MOVEMENT(Ledger.SAVINGS),
    CONTRIBUTION_PAYMENT(Ledger.CONTRIBUTION),
    LOAN_PAYMENT(Ledger.LOAN);

    private final Ledger ledger;

    CompensationStep(Ledger ledger) {
        this.ledger = ledger;
    }

    Ledger ledger() {
        return ledger;
    }
}

package com.solidariaplus.tellertreasury.tellertransactions.domain.transaction;

public enum Purpose {
    SAVINGS_DEPOSIT(Ledger.SAVINGS, Direction.IN),
    SAVINGS_WITHDRAWAL(Ledger.SAVINGS, Direction.OUT),
    ORDINARY_CONTRIBUTION(Ledger.CONTRIBUTION, Direction.IN),
    EXTRAORDINARY_CONTRIBUTION(Ledger.CONTRIBUTION, Direction.IN),
    LOAN_INSTALMENT(Ledger.LOAN, Direction.IN),
    LOAN_PAYOFF(Ledger.LOAN, Direction.IN);

    private final Ledger ledger;
    private final Direction direction;

    Purpose(Ledger ledger, Direction direction) {
        this.ledger = ledger;
        this.direction = direction;
    }

    public Ledger ledger() {
        return ledger;
    }

    public Direction direction() {
        return direction;
    }

    public boolean isLoan() {
        return ledger == Ledger.LOAN;
    }
}

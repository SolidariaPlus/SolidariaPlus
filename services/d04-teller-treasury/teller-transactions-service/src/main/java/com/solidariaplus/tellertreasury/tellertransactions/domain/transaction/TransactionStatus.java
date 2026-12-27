package com.solidariaplus.tellertreasury.tellertransactions.domain.transaction;

public enum TransactionStatus {
    PENDING,
    COMPLETED,
    UNRESOLVED,
    FAILED,
    REVERSED;

    public boolean isSettled() {
        return this != PENDING && this != UNRESOLVED;
    }

    public boolean movedCash() {
        return this == COMPLETED || this == REVERSED;
    }
}

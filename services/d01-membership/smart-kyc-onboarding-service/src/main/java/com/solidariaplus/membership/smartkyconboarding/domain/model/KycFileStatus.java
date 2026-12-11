package com.solidariaplus.membership.smartkyconboarding.domain.model;

public enum KycFileStatus {
    OPEN,
    PROCESSING,
    READY_FOR_REVIEW,
    CERTIFIED,
    REJECTED;

    public boolean isFinal() {
        return this == CERTIFIED || this == REJECTED;
    }
}

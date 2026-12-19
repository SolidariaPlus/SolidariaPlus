package com.solidaria.savings.domain.exception;

/** Thrown when a hold id is unknown to the account. */
public class HoldNotFoundException extends DomainException {

    private static final long serialVersionUID = 1L;

    public HoldNotFoundException(String holdId) {
        super("HOLD_NOT_FOUND", "Hold " + holdId + " does not exist on this account");
    }
}

package com.solidaria.savings.domain.exception;

/**
 * Thrown when an attempt is made to release a hold that has already been released.
 * RN-02-05: No double-release of holds.
 */
public class HoldAlreadyReleasedException extends DomainException {

    public HoldAlreadyReleasedException(String holdId) {
        super("HOLD_ALREADY_RELEASED", "Hold " + holdId + " has already been released");
    }
}

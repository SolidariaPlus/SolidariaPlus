package com.solidariaplus.membership.membermanagement.domain.error;

public class InvalidStateTransitionException extends DomainException {
    public InvalidStateTransitionException(String currentState, String targetState, String operation) {
        super(
                "INVALID_STATE_TRANSITION",
                String.format(
                        "Invalid state transition from %s to %s for operation: %s",
                        currentState, targetState, operation));
    }
}

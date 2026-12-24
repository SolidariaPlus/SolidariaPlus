package com.solidaria.savings.domain.exception;

/**
 * Thrown when an account is not in a state that permits the requested operation.
 */
public class InvalidAccountStateException extends DomainException {

    public InvalidAccountStateException(String accountId, String currentStatus, String requiredStatus) {
        super(
                "INVALID_ACCOUNT_STATE",
                "Account " + accountId + " is in status " + currentStatus + ", required status: " + requiredStatus);
    }
}

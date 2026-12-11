package com.solidaria.savings.domain.exception;

/**
 * Thrown when an attempt is made to open a second account for the same member.
 * RN-02-01: Single account per member.
 */
public class AccountAlreadyOpenedException extends DomainException {

    public AccountAlreadyOpenedException(String memberId) {
        super("ACCOUNT_ALREADY_OPENED", "Member " + memberId + " already has an open savings account");
    }
}

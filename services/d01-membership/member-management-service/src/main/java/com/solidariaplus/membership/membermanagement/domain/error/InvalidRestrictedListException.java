package com.solidariaplus.membership.membermanagement.domain.error;

/** A restricted list that can never be screened; the reason is a code, never a value of the file. */
public class InvalidRestrictedListException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final String reason;

    public InvalidRestrictedListException(String reason) {
        super(reason);
        this.reason = reason;
    }

    public String reason() {
        return reason;
    }
}

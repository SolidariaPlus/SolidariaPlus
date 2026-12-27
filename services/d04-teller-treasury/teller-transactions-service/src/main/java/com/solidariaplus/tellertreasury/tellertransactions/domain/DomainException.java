package com.solidariaplus.tellertreasury.tellertransactions.domain;

/** A broken business rule; {@link #code()} is the code of the contract. */
public class DomainException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum Code {
        FORBIDDEN,
        NOT_FOUND,
        VALIDATION_FAILED,
        IDEMPOTENCY_KEY_REUSED,
        CONCURRENT_MODIFICATION,
        DEPENDENCY_UNAVAILABLE,
        RATE_LIMITED,
        SAME_PERSON_NOT_ALLOWED,
        MEMBER_NOT_ELIGIBLE,
        INSUFFICIENT_FUNDS,
        TELLER_SESSION_NOT_OPEN,
        TELLER_SESSION_CASH_INSUFFICIENT,
        TELLER_SINGLE_OPERATION_LIMIT_EXCEEDED,
        TELLER_ITEMS_TOTAL_MISMATCH,
        TELLER_OPERATION_UNRESOLVED,
        TELLER_REVERSAL_WINDOW_EXPIRED,
        TELLER_WITHDRAWAL_CODE_INVALID
    }

    private final Code code;

    public DomainException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public static DomainException invalid(String message) {
        return new DomainException(Code.VALIDATION_FAILED, message);
    }

    public Code code() {
        return code;
    }
}

package com.solidaria.savings.application.exception;

/**
 * A command or query was rejected for a business reason. Adapters translate {@link #kind()} into the stable error
 * codes of the contracts (gRPC {@code ErrorCode}, GraphQL {@code SavingsErrorCode}).
 */
public class SavingsApplicationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** Business reasons shared by every transport. */
    public enum Kind {
        ACCOUNT_NOT_FOUND,
        ACCOUNT_CLOSED,
        INSUFFICIENT_FUNDS,
        HOLD_NOT_FOUND,
        MEMBER_NOT_ELIGIBLE,
        VALIDATION_FAILED,
        IDEMPOTENCY_KEY_REUSED,
        LIMIT_BREACH
    }

    private final Kind kind;

    public SavingsApplicationException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public SavingsApplicationException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}

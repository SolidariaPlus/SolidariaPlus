package com.solidariaplus.savings.interestandcontributions.domain;

/** A business rule was broken; adapters map {@link #code()} to the codes of the contracts. */
public class DomainException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum Code {
        VALIDATION_FAILED,
        MEMBER_NOT_FOUND,
        RATE_ABOVE_LEGAL_MAXIMUM,
        RATE_NOT_CONFIGURED,
        INVALID_MINUTES_REFERENCE
    }

    private final Code code;

    public DomainException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}

package com.solidariaplus.tellertreasury.vaultreconciliation.model;

/** A broken rule. The code reaches the client in the GraphQL errors. */
public class BusinessRuleException extends RuntimeException {

    public enum Code {
        INVALID_COUNT,
        INSUFFICIENT_VAULT_FUNDS,
        SESSION_ALREADY_OPEN,
        SESSION_NOT_OPEN,
        JUSTIFICATION_REQUIRED,
        NOT_FOUND,
        SAME_PERSON_NOT_ALLOWED,
        ALREADY_RESOLVED,
        OPENING_AUTHORIZATION_REQUIRED,
        VALIDATION_FAILED
    }

    private final Code code;

    public BusinessRuleException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}

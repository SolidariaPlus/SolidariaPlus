package com.solidariaplus.membership.membermanagement.domain.error;

/** Error codes published in {@code extensions.code} by the GraphQL contract. */
public enum ErrorCode {
    VALIDATION_FAILED("The request is not valid"),
    NOT_FOUND("Not found"),
    CONCURRENT_MODIFICATION("The record was modified by another operation"),
    DEPENDENCY_UNAVAILABLE("A required dependency is unavailable"),
    MEMBER_NOT_FOUND("Member not found"),
    MEMBER_NOT_ELIGIBLE("The member is not eligible for this operation"),
    IDENTITY_NUMBER_INVALID("The identity number is not valid"),
    IDENTITY_NUMBER_ALREADY_REGISTERED("The identity number is already registered"),
    BOND_NOT_CERTIFIED("The common bond has not been certified"),
    ASSEMBLY_MINUTES_REQUIRED("Assembly minutes are required"),
    ACCESS_RECORD_FAILED("The access could not be recorded, so the document is not delivered"),
    SETTLEMENT_OBLIGATIONS_EXCEED_POSITION("The obligations exceed the position of the member"),
    SAME_PERSON_NOT_ALLOWED("The settlement must be authorized by a different person");

    private final String message;

    ErrorCode(String message) {
        this.message = message;
    }

    /** Fixed text: error messages never carry personal data. */
    public String message() {
        return message;
    }
}

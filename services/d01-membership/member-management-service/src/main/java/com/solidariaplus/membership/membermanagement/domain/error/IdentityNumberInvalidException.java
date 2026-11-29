package com.solidariaplus.membership.membermanagement.domain.error;

public class IdentityNumberInvalidException extends DomainException {
    public IdentityNumberInvalidException(String identityNumber) {
        super("IDENTITY_NUMBER_INVALID", "Invalid identity number: " + identityNumber);
    }
}

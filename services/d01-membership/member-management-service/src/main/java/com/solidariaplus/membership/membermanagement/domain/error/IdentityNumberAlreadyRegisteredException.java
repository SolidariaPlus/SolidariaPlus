package com.solidariaplus.membership.membermanagement.domain.error;

public class IdentityNumberAlreadyRegisteredException extends DomainException {
    public IdentityNumberAlreadyRegisteredException(String identityNumber) {
        super("IDENTITY_NUMBER_ALREADY_REGISTERED", "Identity number already registered: " + identityNumber);
    }
}

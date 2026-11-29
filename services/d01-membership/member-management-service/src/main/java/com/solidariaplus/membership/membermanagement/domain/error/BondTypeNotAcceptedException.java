package com.solidariaplus.membership.membermanagement.domain.error;

public class BondTypeNotAcceptedException extends DomainException {
    public BondTypeNotAcceptedException(String bondType) {
        super("BOND_TYPE_NOT_ACCEPTED", "Bond type not accepted: " + bondType);
    }
}

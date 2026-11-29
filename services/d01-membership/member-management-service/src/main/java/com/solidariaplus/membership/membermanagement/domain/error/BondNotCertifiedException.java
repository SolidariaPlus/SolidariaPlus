package com.solidariaplus.membership.membermanagement.domain.error;

public class BondNotCertifiedException extends DomainException {
    public BondNotCertifiedException(String memberId) {
        super("BOND_NOT_CERTIFIED", "Common bond not certified for member: " + memberId);
    }
}

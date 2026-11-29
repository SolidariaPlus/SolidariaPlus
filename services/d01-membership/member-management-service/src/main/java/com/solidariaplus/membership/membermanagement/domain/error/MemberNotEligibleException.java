package com.solidariaplus.membership.membermanagement.domain.error;

public class MemberNotEligibleException extends DomainException {
    public MemberNotEligibleException(String memberId) {
        super("MEMBER_NOT_ELIGIBLE", "Member not eligible for this operation: " + memberId);
    }
}

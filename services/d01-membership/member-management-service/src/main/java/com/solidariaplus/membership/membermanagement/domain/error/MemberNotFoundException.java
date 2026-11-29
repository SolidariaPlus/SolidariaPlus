package com.solidariaplus.membership.membermanagement.domain.error;

public class MemberNotFoundException extends DomainException {
    public MemberNotFoundException(String memberId) {
        super("MEMBER_NOT_FOUND", "Member not found: " + memberId);
    }
}

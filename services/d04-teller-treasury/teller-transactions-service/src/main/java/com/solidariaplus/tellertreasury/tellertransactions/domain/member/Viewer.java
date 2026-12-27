package com.solidariaplus.tellertreasury.tellertransactions.domain.member;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;

/** Who reads member data; {@code member} is set for the MEMBER role only. */
public record Viewer(ViewerRole role, MemberId member) {

    private static final int VISIBLE_CHARACTERS = 4;

    public Viewer {
        if (role == ViewerRole.MEMBER && member == null) {
            throw new DomainException(DomainException.Code.FORBIDDEN, "The caller has no member identity");
        }
    }

    public void ensureCanRead(MemberId owner) {
        if (role == ViewerRole.MEMBER && !owner.equals(member)) {
            throw new DomainException(DomainException.Code.NOT_FOUND, "Receipt not found");
        }
    }

    public String referenceOf(MemberId owner) {
        String full = owner.value().toString();
        return role == ViewerRole.TELLER ? "****" + full.substring(full.length() - VISIBLE_CHARACTERS) : full;
    }
}

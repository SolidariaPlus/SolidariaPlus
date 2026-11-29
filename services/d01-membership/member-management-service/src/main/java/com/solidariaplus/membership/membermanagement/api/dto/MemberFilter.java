package com.solidariaplus.membership.membermanagement.api.dto;

import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import java.time.LocalDate;

public class MemberFilter {
    private MemberStatus status;
    private BondType bondType;
    private String memberNumber;
    private LocalDate registeredFrom;
    private LocalDate registeredTo;

    public MemberStatus getStatus() {
        return status;
    }

    public void setStatus(MemberStatus status) {
        this.status = status;
    }

    public BondType getBondType() {
        return bondType;
    }

    public void setBondType(BondType bondType) {
        this.bondType = bondType;
    }

    public String getMemberNumber() {
        return memberNumber;
    }

    public void setMemberNumber(String memberNumber) {
        this.memberNumber = memberNumber;
    }

    public LocalDate getRegisteredFrom() {
        return registeredFrom;
    }

    public void setRegisteredFrom(LocalDate registeredFrom) {
        this.registeredFrom = registeredFrom;
    }

    public LocalDate getRegisteredTo() {
        return registeredTo;
    }

    public void setRegisteredTo(LocalDate registeredTo) {
        this.registeredTo = registeredTo;
    }
}

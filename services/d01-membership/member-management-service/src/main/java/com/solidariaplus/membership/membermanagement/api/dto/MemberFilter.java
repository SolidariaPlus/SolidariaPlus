package com.solidariaplus.membership.membermanagement.api.dto;

import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import java.time.LocalDate;

public record MemberFilter(
        MemberStatus status,
        BondType bondType,
        String memberNumber,
        LocalDate registeredFrom,
        LocalDate registeredTo) {}

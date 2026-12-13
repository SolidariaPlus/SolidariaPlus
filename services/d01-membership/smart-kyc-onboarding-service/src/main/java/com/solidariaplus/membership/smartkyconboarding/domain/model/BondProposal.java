package com.solidariaplus.membership.smartkyconboarding.domain.model;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;

public record BondProposal(BondType bondType, BondDecision proposedOutcome) {
    public BondProposal {
        if (bondType == null || proposedOutcome == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Bond type and proposed outcome are required");
        }
    }
}

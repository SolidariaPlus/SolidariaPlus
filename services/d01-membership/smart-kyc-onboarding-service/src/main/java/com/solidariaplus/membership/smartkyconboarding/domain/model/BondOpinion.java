package com.solidariaplus.membership.smartkyconboarding.domain.model;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import java.time.Instant;
import java.util.List;

public record BondOpinion(
        BondProposal proposal,
        String ruleSetVersion,
        List<BondReasonCode> reasonCodes,
        Instant proposedAt,
        BondDecision decision,
        String decidedBySub,
        Instant decidedAt) {

    public BondOpinion {
        if (proposal == null || ruleSetVersion == null || ruleSetVersion.isBlank() || proposedAt == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Bond proposal fields are required");
        }
        reasonCodes = reasonCodes == null ? List.of() : List.copyOf(reasonCodes);
        if (decision == null && (decidedBySub != null || decidedAt != null)) {
            throw new DomainException(
                    ErrorCode.VALIDATION_FAILED, "An undecided opinion cannot have decision metadata");
        }
        if (decision != null && (decidedBySub == null || decidedBySub.isBlank() || decidedAt == null)) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "A final decision requires actor and time");
        }
        if (decision == BondDecision.REJECTED && reasonCodes.isEmpty()) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "A rejected bond requires a reason");
        }
    }

    public static BondOpinion proposed(
            BondProposal proposal, String ruleSetVersion, List<BondReasonCode> reasonCodes, Instant proposedAt) {
        return new BondOpinion(proposal, ruleSetVersion, reasonCodes, proposedAt, null, null, null);
    }

    public BondOpinion decide(BondDecision finalDecision, String actorSub, Instant at, boolean identityConfirmed) {
        if (decision != null) {
            throw new DomainException(ErrorCode.BOND_ALREADY_DECIDED, "Bond opinion is final");
        }
        if (!identityConfirmed) {
            throw new DomainException(ErrorCode.IDENTITY_CONFIRMATION_REQUIRED, "Identity must be confirmed first");
        }
        if (finalDecision == null || actorSub == null || actorSub.isBlank() || at == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Decision fields are required");
        }
        List<BondReasonCode> finalReasons = reasonCodes;
        if (finalDecision == BondDecision.REJECTED && finalReasons.isEmpty()) {
            finalReasons = List.of(BondReasonCode.OTHER);
        }
        return new BondOpinion(proposal, ruleSetVersion, finalReasons, proposedAt, finalDecision, actorSub, at);
    }
}

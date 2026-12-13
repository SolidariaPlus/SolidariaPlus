package com.solidariaplus.membership.smartkyconboarding.domain.service;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondDecision;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondEvidenceOutcome;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondOpinion;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondProposal;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondReasonCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondType;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Deterministic common-bond rules; any AI output remains an unfinalized proposal. */
public final class BondRuleEngine {
    public static final String RULE_SET_VERSION = "1.0";

    public BondOpinion evaluate(BondType bondType, Map<BondType, BondEvidenceOutcome> evidence, Instant at) {
        if (bondType == null || evidence == null || at == null) {
            throw new DomainException(
                    ErrorCode.VALIDATION_FAILED, "Bond type, evidence, and evaluation time are required");
        }
        BondEvidenceOutcome outcome = evidence.getOrDefault(bondType, BondEvidenceOutcome.MISSING);
        BondDecision proposal =
                outcome == BondEvidenceOutcome.VERIFIED ? BondDecision.CERTIFIED : BondDecision.REJECTED;
        List<BondReasonCode> reasons = switch (outcome) {
            case VERIFIED -> List.of();
            case MISSING -> List.of(BondReasonCode.EVIDENCE_MISSING);
            case INCONSISTENT -> List.of(BondReasonCode.EVIDENCE_INCONSISTENT);
            case TYPE_NOT_MET -> List.of(BondReasonCode.BOND_TYPE_NOT_MET);
            case DOCUMENT_INVALID -> List.of(BondReasonCode.DOCUMENT_INVALID);
        };
        return BondOpinion.proposed(new BondProposal(bondType, proposal), RULE_SET_VERSION, reasons, at);
    }
}

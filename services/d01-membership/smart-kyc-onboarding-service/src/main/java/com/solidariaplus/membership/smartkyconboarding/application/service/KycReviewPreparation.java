package com.solidariaplus.membership.smartkyconboarding.application.service;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.event.KycFileReady;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Audience;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondOpinion;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Document;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.DocumentExtractionPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.IdGeneratorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.service.BondRuleEngine;
import java.time.Instant;
import java.util.Map;

final class KycReviewPreparation {
    private final DocumentExtractionPort extraction;
    private final BondRuleEngine bondRules;
    private final IdGeneratorPort idGenerator;

    KycReviewPreparation(DocumentExtractionPort extraction, BondRuleEngine bondRules, IdGeneratorPort idGenerator) {
        this.extraction = extraction;
        this.bondRules = bondRules;
        this.idGenerator = idGenerator;
    }

    PreparedReview prepare(KycFile readyFile, Instant readyAt) {
        Document bondEvidence = readyFile.documents().stream()
                .filter(document -> document.docType() == DocumentType.BOND_EVIDENCE)
                .findFirst()
                .orElseThrow(() -> new DomainException(ErrorCode.KYC_FILE_NOT_READY, "Bond evidence slot is required"));
        DocumentExtractionPort.BondEvidenceAssessment assessment =
                extraction.assessBondEvidence(bondEvidence.documentId(), bondEvidence.s3Key());
        BondOpinion proposal =
                bondRules.evaluate(assessment.bondType(), Map.of(assessment.bondType(), assessment.outcome()), readyAt);
        KycFile fileWithProposal = readyFile.proposeBond(proposal, readyAt);
        KycFileReady event = new KycFileReady(
                idGenerator.newUuidV7(),
                fileWithProposal.fileId(),
                fileWithProposal.memberId(),
                fileWithProposal.extractionMode(),
                readyAt,
                Audience.TELLER);
        return new PreparedReview(fileWithProposal, event);
    }

    record PreparedReview(KycFile file, KycFileReady event) {}
}

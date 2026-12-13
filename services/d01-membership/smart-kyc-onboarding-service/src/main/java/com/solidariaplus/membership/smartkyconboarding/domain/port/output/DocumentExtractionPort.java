package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondEvidenceOutcome;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractedFields;
import java.util.UUID;

public interface DocumentExtractionPort {
    ExtractedFields extractWithTextract(UUID documentId, String objectKey);

    ExtractedFields extractWithNovaLite(UUID documentId, String objectKey, ExtractedFields textractFields);

    Double compareFaces(UUID kycFileId, UUID documentId, String objectKey);

    boolean isNovaLiteAvailable();

    boolean isRekognitionAvailable();

    BondEvidenceAssessment assessBondEvidence(UUID documentId, String objectKey);

    record BondEvidenceAssessment(BondType bondType, BondEvidenceOutcome outcome) {
        public BondEvidenceAssessment {
            if (bondType == null || outcome == null) {
                throw new DomainException(ErrorCode.VALIDATION_FAILED, "Bond evidence assessment fields are required");
            }
        }
    }
}

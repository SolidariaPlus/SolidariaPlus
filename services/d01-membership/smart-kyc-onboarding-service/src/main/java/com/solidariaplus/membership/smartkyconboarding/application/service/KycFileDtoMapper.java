package com.solidariaplus.membership.smartkyconboarding.application.service;

import com.solidariaplus.membership.smartkyconboarding.application.dto.BondOpinionDto;
import com.solidariaplus.membership.smartkyconboarding.application.dto.ConfirmedIdentityDto;
import com.solidariaplus.membership.smartkyconboarding.application.dto.DocumentDto;
import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Document;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentStatus;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

final class KycFileDtoMapper {
    private KycFileDtoMapper() {}

    static KycFileDto from(KycFile file) {
        return from(file, Map.of(), null);
    }

    static KycFileDto from(KycFile file, Map<UUID, String> uploadUrls, Instant uploadUrlExpiresAt) {
        return new KycFileDto(
                file.fileId(),
                file.memberId(),
                file.status().name(),
                file.extractionMode().name(),
                file.openedBySub(),
                file.openedAt(),
                file.updatedAt(),
                file.version(),
                file.documents().stream()
                        .map(document -> document(document, uploadUrls.get(document.documentId()), uploadUrlExpiresAt))
                        .toList(),
                file.identity() == null
                        ? null
                        : new ConfirmedIdentityDto(
                                file.identity().names(),
                                file.identity().idNumber(),
                                file.identity().birthDate(),
                                file.identity().expiryDate(),
                                file.identity().checkDigitValid(),
                                file.identity().confirmedBySub(),
                                file.identity().confirmedAt()),
                file.opinion() == null
                        ? null
                        : new BondOpinionDto(
                                file.opinion().proposal().bondType().name(),
                                file.opinion().ruleSetVersion(),
                                file.opinion().reasonCodes().stream()
                                        .map(Enum::name)
                                        .toList(),
                                file.opinion().proposedAt(),
                                file.opinion().decision() == null
                                        ? null
                                        : file.opinion().decision().name(),
                                file.opinion().decidedBySub(),
                                file.opinion().decidedAt()));
    }

    private static DocumentDto document(Document document, String uploadUrl, Instant uploadUrlExpiresAt) {
        return new DocumentDto(
                document.documentId(),
                document.docType().name(),
                apiDocumentStatus(document.status()),
                document.s3Key() == null ? "" : document.s3Key(),
                document.sha256() == null ? "" : document.sha256(),
                document.mismatches().stream().map(Enum::name).sorted().toList(),
                document.faceSimilarity(),
                document.readers().stream().sorted().toList(),
                document.attempts(),
                document.processedAt(),
                uploadUrl,
                uploadUrl == null ? null : uploadUrlExpiresAt);
    }

    private static String apiDocumentStatus(DocumentStatus status) {
        return switch (status) {
            case AWAITING_UPLOAD, PROCESSING -> "PROCESSING";
            case PROCESSED -> "READY";
            case FAILED -> "FAILED";
        };
    }
}

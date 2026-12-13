package com.solidariaplus.membership.smartkyconboarding.domain.service;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Document;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentSlot;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.IdGeneratorPort;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public final class KycFileFactory {
    private final IdGeneratorPort idGenerator;

    public KycFileFactory(IdGeneratorPort idGenerator) {
        if (idGenerator == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "ID generator is required");
        }
        this.idGenerator = idGenerator;
    }

    public KycFile open(UUID fileId, UUID memberId, String openedBySub, Instant at, ExtractionMode extractionMode) {
        List<DocumentSlot> slots = Arrays.stream(DocumentType.values())
                .map(type -> new DocumentSlot(type, Document.awaitingUpload(idGenerator.newUuidV7(), type)))
                .toList();
        return KycFile.open(fileId, memberId, openedBySub, at, extractionMode, slots);
    }
}

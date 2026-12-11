package com.solidariaplus.membership.smartkyconboarding.application.service;

import com.solidariaplus.membership.smartkyconboarding.application.command.OpenKycFileCommand;
import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import com.solidariaplus.membership.smartkyconboarding.application.observability.KycMetrics;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.OpenKycFileUseCase;
import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.ClockPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.CurrentActorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.DocumentStoragePresignPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.IdGeneratorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepositoryPort;
import com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileDomainService;
import com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileFactory;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class OpenKycFileService implements OpenKycFileUseCase {
    private static final Duration UPLOAD_URL_VALIDITY = Duration.ofMinutes(5);

    private final IdGeneratorPort idGenerator;
    private final KycFileFactory fileFactory;
    private final KycFileDomainService kycFiles;
    private final KycFileRepositoryPort repository;
    private final DocumentStoragePresignPort storage;
    private final ClockPort clock;
    private final CurrentActorPort currentActor;
    private final KycMetrics metrics;

    public OpenKycFileService(
            IdGeneratorPort idGenerator,
            KycFileFactory fileFactory,
            KycFileDomainService kycFiles,
            KycFileRepositoryPort repository,
            DocumentStoragePresignPort storage,
            ClockPort clock,
            CurrentActorPort currentActor,
            KycMetrics metrics) {
        this.idGenerator = idGenerator;
        this.fileFactory = fileFactory;
        this.kycFiles = kycFiles;
        this.repository = repository;
        this.storage = storage;
        this.clock = clock;
        this.currentActor = currentActor;
        this.metrics = metrics;
    }

    @Override
    public KycFileDto open(UUID memberId, String extractionMode, String actorSub) {
        ExtractionMode mode = parseExtractionMode(extractionMode);
        String subject = actorSub == null
                ? currentActor.actorSub().orElseThrow(() -> new DomainException(ErrorCode.FORBIDDEN, "Actor required"))
                : actorSub;
        Instant openedAt = clock.now();
        UUID fileId = idGenerator.newUuidV7();
        kycFiles.ensureNotAlreadyOpen(fileId);
        KycFile file = fileFactory.open(fileId, memberId, subject, openedAt, mode);
        KycFile persisted = repository.saveNewFileWithSlots(file);

        Instant expiresAt = clock.now().plus(UPLOAD_URL_VALIDITY);
        Map<UUID, String> uploadUrls = new LinkedHashMap<>();
        persisted
                .documents()
                .forEach(document -> uploadUrls.put(
                        document.documentId(),
                        storage.presignUpload(persisted.fileId(), document.documentId(), UPLOAD_URL_VALIDITY)
                                .toString()));

        KycFile withUrlExpiry = persisted.setUploadUrlExpiresAt(expiresAt, clock.now());
        KycFile savedWithUrlExpiry = repository.save(withUrlExpiry, persisted.version());
        metrics.kycFileOpened();
        return KycFileDtoMapper.from(savedWithUrlExpiry, uploadUrls, expiresAt);
    }

    @Override
    public KycFileDto open(OpenKycFileCommand command) {
        return OpenKycFileUseCase.super.open(command);
    }

    private static ExtractionMode parseExtractionMode(String value) {
        if (value == null || value.isBlank()) {
            return ExtractionMode.AI_ASSISTED;
        }
        try {
            return ExtractionMode.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Extraction mode is invalid");
        }
    }
}

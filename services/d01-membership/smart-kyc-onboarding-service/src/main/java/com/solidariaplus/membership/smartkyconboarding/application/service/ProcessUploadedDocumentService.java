package com.solidariaplus.membership.smartkyconboarding.application.service;

import com.solidariaplus.membership.smartkyconboarding.application.command.ProcessUploadedDocumentCommand;
import com.solidariaplus.membership.smartkyconboarding.application.dto.ProcessUploadedDocumentDto;
import com.solidariaplus.membership.smartkyconboarding.application.observability.KycMetrics;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ProcessUploadedDocumentUseCase;
import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Document;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentMismatch;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentStatus;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractedFields;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFileStatus;
import com.solidariaplus.membership.smartkyconboarding.domain.model.UuidV7;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.ClockPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.DocumentExtractionPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.DocumentStoragePresignPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.IdGeneratorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepositoryPort;
import com.solidariaplus.membership.smartkyconboarding.domain.service.BondRuleEngine;
import com.solidariaplus.membership.smartkyconboarding.domain.service.ExtractionCrossCheck;
import com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileDomainService;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;

public final class ProcessUploadedDocumentService implements ProcessUploadedDocumentUseCase {
    private final KycFileDomainService kycFiles;
    private final KycFileRepositoryPort repository;
    private final DocumentStoragePresignPort storage;
    private final DocumentExtractionPort extraction;
    private final BondRuleEngine bondRules;
    private final IdGeneratorPort idGenerator;
    private final ClockPort clock;
    private final KycMetrics metrics;

    public ProcessUploadedDocumentService(
            KycFileDomainService kycFiles,
            KycFileRepositoryPort repository,
            DocumentStoragePresignPort storage,
            DocumentExtractionPort extraction,
            BondRuleEngine bondRules,
            IdGeneratorPort idGenerator,
            ClockPort clock,
            KycMetrics metrics) {
        this.kycFiles = kycFiles;
        this.repository = repository;
        this.storage = storage;
        this.extraction = extraction;
        this.bondRules = bondRules;
        this.idGenerator = idGenerator;
        this.clock = clock;
        this.metrics = metrics;
    }

    @Override
    public ProcessUploadedDocumentDto process(ProcessUploadedDocumentCommand command) {
        Instant startedAt = clock.now();
        try {
            return processJob(command);
        } finally {
            metrics.documentProcessingDuration(Duration.between(startedAt, clock.now()));
        }
    }

    private ProcessUploadedDocumentDto processJob(ProcessUploadedDocumentCommand command) {
        validate(command);
        KycFile current = kycFiles.requireExists(command.kycFileId());
        Document currentDocument = current.documents().stream()
                .filter(document -> document.documentId().equals(command.documentId()))
                .findFirst()
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "Document not found in KYC file"));
        if (currentDocument.docType() != command.documentType()) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Uploaded document type does not match its slot");
        }
        if (currentDocument.status() == DocumentStatus.PROCESSING
                || currentDocument.status() == DocumentStatus.PROCESSED) {
            return result(ProcessUploadedDocumentDto.Outcome.DUPLICATE_SUPPRESSED, current);
        }
        if (current.status() != KycFileStatus.OPEN && current.status() != KycFileStatus.PROCESSING) {
            throw new DomainException(ErrorCode.KYC_FILE_NOT_READY, "KYC file cannot accept uploaded documents");
        }

        DocumentStoragePresignPort.UploadedDocumentMetadata metadata = storage.uploadedMetadata(command.objectKey());
        Instant claimedAt = clock.now();
        Document upload = currentDocument;
        if (upload.status() == DocumentStatus.AWAITING_UPLOAD) {
            if (upload.uploadUrlExpiresAt() == null) {
                throw new DomainException(ErrorCode.VALIDATION_FAILED, "Document upload URL expiry is missing");
            }
            upload = upload.recordUpload(
                    command.objectKey(), metadata.versionId(), metadata.sha256(), upload.uploadUrlExpiresAt());
        } else if (!command.objectKey().equals(upload.s3Key())
                || !metadata.versionId().equals(upload.s3VersionId())
                || !metadata.sha256().equalsIgnoreCase(upload.sha256())) {
            throw new DomainException(
                    ErrorCode.VALIDATION_FAILED, "Retry metadata does not match the uploaded document");
        }

        Document processingDocument = upload.beginProcessing();
        KycFile processingFile =
                current.status() == KycFileStatus.OPEN ? current.transitionToProcessing(claimedAt) : current;
        processingFile = processingFile.replaceDocument(processingDocument, claimedAt);
        if (!repository.claimUploadedDocument(command.jobId(), processingFile, current.version())) {
            return result(
                    ProcessUploadedDocumentDto.Outcome.DUPLICATE_SUPPRESSED, kycFiles.requireExists(current.fileId()));
        }

        ExtractedFields textractFields;
        try {
            textractFields = extraction.extractWithTextract(command.documentId(), command.objectKey());
        } catch (RuntimeException exception) {
            return returnToManualCapture(processingFile, processingDocument);
        }

        ExtractionResult extractionResult = extract(command, processingFile, textractFields);
        Instant processedAt = clock.now();
        Document processedDocument = processingDocument.markProcessed(
                extractionResult.fields(),
                extractionResult.mismatches(),
                extractionResult.faceSimilarity(),
                Set.of(),
                processedAt);
        KycFile updated = processingFile;
        if (extractionResult.fallbackUsed()) {
            updated = updated.useTextOnlyExtraction(processedAt);
        }
        updated = updated.replaceDocument(processedDocument, processedAt);

        boolean allDocumentsProcessed =
                updated.documents().stream().allMatch(document -> document.status() == DocumentStatus.PROCESSED);
        if (!allDocumentsProcessed) {
            KycFile saved = repository.save(updated, processingFile.version());
            metrics.documentProcessed(updated.extractionMode(), extractionResult.fallbackUsed());
            return result(ProcessUploadedDocumentDto.Outcome.PROCESSED, saved);
        }

        Instant readyAt = clock.now();
        KycFile ready = updated.markReadyForReview(updated.extractionMode(), readyAt);
        KycReviewPreparation.PreparedReview prepared =
                new KycReviewPreparation(extraction, bondRules, idGenerator).prepare(ready, readyAt);
        KycFile saved =
                repository.saveReadyForReviewWithEvent(prepared.file(), prepared.event(), processingFile.version());
        metrics.documentProcessed(updated.extractionMode(), extractionResult.fallbackUsed());
        return result(ProcessUploadedDocumentDto.Outcome.READY_FOR_REVIEW, saved);
    }

    private ExtractionResult extract(
            ProcessUploadedDocumentCommand command, KycFile file, ExtractedFields textractFields) {
        if (file.extractionMode() != ExtractionMode.AI_ASSISTED) {
            return ExtractionResult.textOnly(textractFields, false);
        }
        try {
            if (!extraction.isNovaLiteAvailable()
                    || (command.documentType() == DocumentType.PORTRAIT && !extraction.isRekognitionAvailable())) {
                return ExtractionResult.textOnly(textractFields, true);
            }
            ExtractedFields novaFields =
                    extraction.extractWithNovaLite(command.documentId(), command.objectKey(), textractFields);
            Double faceSimilarity = command.documentType() == DocumentType.PORTRAIT
                    ? extraction.compareFaces(file.fileId(), command.documentId(), command.objectKey())
                    : null;
            Set<DocumentMismatch> mismatches = ExtractionCrossCheck.mismatches(novaFields, textractFields);
            return new ExtractionResult(textractFields, mismatches, faceSimilarity, false);
        } catch (RuntimeException exception) {
            return ExtractionResult.textOnly(textractFields, true);
        }
    }

    private ProcessUploadedDocumentDto returnToManualCapture(KycFile processingFile, Document processingDocument) {
        Document failed = processingDocument.markFailed();
        KycFile manual = processingFile.returnToManualCapture(failed, clock.now());
        KycFile saved = repository.save(manual, processingFile.version());
        metrics.documentProcessed(ExtractionMode.MANUAL, true);
        return result(ProcessUploadedDocumentDto.Outcome.MANUAL_CAPTURE_REQUIRED, saved);
    }

    private static ProcessUploadedDocumentDto result(ProcessUploadedDocumentDto.Outcome outcome, KycFile file) {
        return new ProcessUploadedDocumentDto(outcome, KycFileDtoMapper.from(file));
    }

    private static void validate(ProcessUploadedDocumentCommand command) {
        if (command == null
                || command.jobId() == null
                || command.kycFileId() == null
                || command.documentId() == null
                || command.documentType() == null
                || command.objectKey() == null
                || command.objectKey().isBlank()
                || command.uploadedAt() == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Uploaded document job is invalid");
        }
        UuidV7.require(command.jobId(), "jobId");
    }

    private record ExtractionResult(
            ExtractedFields fields, Set<DocumentMismatch> mismatches, Double faceSimilarity, boolean fallbackUsed) {
        private static ExtractionResult textOnly(ExtractedFields fields, boolean fallbackUsed) {
            return new ExtractionResult(fields, Set.of(), null, fallbackUsed);
        }
    }
}

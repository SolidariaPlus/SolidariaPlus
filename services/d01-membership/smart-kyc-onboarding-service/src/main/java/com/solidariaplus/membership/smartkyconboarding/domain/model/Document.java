package com.solidariaplus.membership.smartkyconboarding.domain.model;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record Document(
        UUID documentId,
        DocumentType docType,
        DocumentStatus status,
        String s3Key,
        String s3VersionId,
        String sha256,
        Instant uploadUrlExpiresAt,
        ExtractedFields extractedFields,
        Set<DocumentMismatch> mismatches,
        Double faceSimilarity,
        Set<String> readers,
        int attempts,
        Instant processedAt) {

    public static final int MAX_ATTEMPTS = 5;

    public Document {
        UuidV7.require(documentId, "documentId");
        if (docType == null || status == null || attempts < 0 || attempts > MAX_ATTEMPTS) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Invalid document fields");
        }
        boolean hasStorageMetadata =
                s3Key != null && !s3Key.isBlank() && s3VersionId != null && !s3VersionId.isBlank() && sha256 != null;
        if (status != DocumentStatus.AWAITING_UPLOAD && !hasStorageMetadata) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "An uploaded document requires storage metadata");
        }
        if ((status == DocumentStatus.AWAITING_UPLOAD && attempts != 0)
                || (status != DocumentStatus.AWAITING_UPLOAD && attempts == 0)) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Document attempt count does not match its status");
        }
        mismatches = mismatches == null ? Set.of() : Set.copyOf(mismatches);
        readers = readers == null ? Set.of() : Set.copyOf(readers);
        if (faceSimilarity != null && (faceSimilarity < 0 || faceSimilarity > 1)) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Face similarity must be between 0 and 1");
        }
        if (status == DocumentStatus.PROCESSED && processedAt == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "A processed document requires processedAt");
        }
        if (status == DocumentStatus.PROCESSED && extractedFields == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "A processed document requires extracted fields");
        }
        if (status != DocumentStatus.PROCESSED && processedAt != null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Only processed documents have processedAt");
        }
        if (sha256 != null && !sha256.matches("[0-9a-fA-F]{64}")) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "sha256 must contain 64 hexadecimal characters");
        }
    }

    public static Document awaitingUpload(UUID documentId, DocumentType type) {
        return new Document(
                documentId,
                type,
                DocumentStatus.AWAITING_UPLOAD,
                null,
                null,
                null,
                null,
                null,
                Set.of(),
                null,
                Set.of(),
                0,
                null);
    }

    public Document recordUpload(String key, String versionId, String checksum, Instant urlExpiresAt) {
        if (status != DocumentStatus.AWAITING_UPLOAD) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Only an awaiting document can be uploaded");
        }
        if (key == null
                || key.isBlank()
                || versionId == null
                || versionId.isBlank()
                || checksum == null
                || !checksum.matches("[0-9a-fA-F]{64}")
                || urlExpiresAt == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Upload metadata is invalid");
        }
        return new Document(
                documentId,
                docType,
                status,
                key,
                versionId,
                checksum,
                urlExpiresAt,
                extractedFields,
                mismatches,
                faceSimilarity,
                readers,
                attempts,
                processedAt);
    }

    public Document withUploadUrlExpiresAt(Instant expiresAt) {
        if (status != DocumentStatus.AWAITING_UPLOAD || expiresAt == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Only awaiting documents have upload URL expiry");
        }
        return new Document(
                documentId,
                docType,
                status,
                s3Key,
                s3VersionId,
                sha256,
                expiresAt,
                extractedFields,
                mismatches,
                faceSimilarity,
                readers,
                attempts,
                processedAt);
    }

    public Document beginProcessing() {
        if (status != DocumentStatus.AWAITING_UPLOAD && status != DocumentStatus.FAILED) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Document cannot be processed from " + status);
        }
        if (s3Key == null || s3VersionId == null || sha256 == null) {
            throw new DomainException(ErrorCode.KYC_FILE_NOT_READY, "Document must be uploaded before processing");
        }
        if (attempts == MAX_ATTEMPTS) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Document has exhausted its processing attempts");
        }
        return new Document(
                documentId,
                docType,
                DocumentStatus.PROCESSING,
                s3Key,
                s3VersionId,
                sha256,
                uploadUrlExpiresAt,
                extractedFields,
                mismatches,
                faceSimilarity,
                readers,
                attempts + 1,
                null);
    }

    public Document markProcessed(
            ExtractedFields fields,
            Set<DocumentMismatch> detectedMismatches,
            Double similarity,
            Set<String> documentReaders,
            Instant at) {
        requireProcessing();
        return new Document(
                documentId,
                docType,
                DocumentStatus.PROCESSED,
                s3Key,
                s3VersionId,
                sha256,
                uploadUrlExpiresAt,
                fields,
                detectedMismatches,
                similarity,
                documentReaders,
                attempts,
                at);
    }

    public Document markFailed() {
        requireProcessing();
        return new Document(
                documentId,
                docType,
                DocumentStatus.FAILED,
                s3Key,
                s3VersionId,
                sha256,
                uploadUrlExpiresAt,
                extractedFields,
                mismatches,
                faceSimilarity,
                readers,
                attempts,
                null);
    }

    public Document manuallyProcess(ExtractedFields fields, Instant at) {
        if (status != DocumentStatus.FAILED || fields == null || at == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Only a failed document can be manually processed");
        }
        return new Document(
                documentId,
                docType,
                DocumentStatus.PROCESSED,
                s3Key,
                s3VersionId,
                sha256,
                uploadUrlExpiresAt,
                fields,
                Set.of(),
                faceSimilarity,
                readers,
                attempts,
                at);
    }

    public boolean deadLettered() {
        return status == DocumentStatus.FAILED && attempts == MAX_ATTEMPTS;
    }

    public boolean hasBeenReadBy(String actorSub) {
        return actorSub != null && readers.contains(actorSub);
    }

    private void requireProcessing() {
        if (status != DocumentStatus.PROCESSING) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Document must be processing");
        }
    }
}

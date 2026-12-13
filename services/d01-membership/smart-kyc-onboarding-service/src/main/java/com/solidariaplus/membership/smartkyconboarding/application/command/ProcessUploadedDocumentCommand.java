package com.solidariaplus.membership.smartkyconboarding.application.command;

import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentType;
import java.time.Instant;
import java.util.UUID;

/** Mirrors the KycDocumentUploaded v1 RabbitMQ job payload. */
public record ProcessUploadedDocumentCommand(
        UUID jobId, UUID kycFileId, UUID documentId, DocumentType documentType, String objectKey, Instant uploadedAt) {}

package com.solidariaplus.membership.smartkyconboarding.domain.model;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.event.KycDocumentAccessed;
import java.time.Instant;
import java.util.UUID;

/**
 * An atomic domain decision pairing the access record with its audit event.
 * Persistence-before-presigning is enforced by the later application/adapter layer.
 */
public record DocumentAccessAuthorization(AccessRecord accessRecord, KycDocumentAccessed event) {
    public DocumentAccessAuthorization {
        if (accessRecord == null
                || event == null
                || !accessRecord.accessId().equals(event.auditRecord().recordId())
                || !accessRecord.fileId().equals(event.auditRecord().entityId())
                || !accessRecord.actorSub().equals(event.auditRecord().actorSub())) {
            throw new DomainException(ErrorCode.ACCESS_RECORD_FAILED, "Access record and audit event must match");
        }
    }

    public static DocumentAccessAuthorization authorize(
            KycFile file,
            UUID documentId,
            String actorSub,
            ActorRole actorRole,
            AccessChannel channel,
            String grantId,
            Instant accessedAt,
            UUID accessId,
            UUID eventId) {
        if (file == null) {
            throw new DomainException(ErrorCode.NOT_FOUND, "KYC file not found");
        }
        Document document = file.documentSlots().stream()
                .map(DocumentSlot::document)
                .filter(candidate -> candidate.documentId().equals(documentId))
                .findFirst()
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "Document not found in KYC file"));
        if (document.status() != DocumentStatus.PROCESSED) {
            throw new DomainException(ErrorCode.DOCUMENT_NOT_READY, "Only processed documents can be accessed");
        }
        AccessRecord accessRecord = new AccessRecord(
                accessId, file.fileId(), document.documentId(), actorSub, actorRole, channel, grantId, accessedAt);
        AuditRecord auditRecord = new AuditRecord(
                accessId,
                "ACCESS",
                "KYC_DOCUMENT_ACCESSED",
                actorSub,
                actorRole,
                "KycFile",
                file.fileId(),
                "SUCCESS",
                accessedAt);
        return new DocumentAccessAuthorization(accessRecord, new KycDocumentAccessed(eventId, auditRecord));
    }
}

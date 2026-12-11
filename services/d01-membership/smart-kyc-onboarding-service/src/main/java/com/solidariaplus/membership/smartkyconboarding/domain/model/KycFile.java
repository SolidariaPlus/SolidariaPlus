package com.solidariaplus.membership.smartkyconboarding.domain.model;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Immutable aggregate root for KYC file lifecycle and its child records. */
public record KycFile(
        UUID fileId,
        UUID memberId,
        KycFileStatus status,
        ExtractionMode extractionMode,
        String openedBySub,
        Instant openedAt,
        Instant updatedAt,
        int version,
        List<DocumentSlot> documentSlots,
        ConfirmedIdentity confirmedIdentity,
        BondOpinion bondOpinion) {

    public KycFile {
        UuidV7.require(fileId, "fileId");
        UuidV7.require(memberId, "memberId");
        if (status == null
                || extractionMode == null
                || openedBySub == null
                || openedBySub.isBlank()
                || openedAt == null
                || updatedAt == null
                || version < 1) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "KYC file fields are invalid");
        }
        if (documentSlots == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Document slots are required");
        }
        documentSlots = List.copyOf(documentSlots);
        if (documentSlots.isEmpty()) {
            throw new DomainException(
                    ErrorCode.VALIDATION_FAILED, "A KYC file must contain at least one document slot");
        }
        Set<DocumentType> slotTypes = new HashSet<>();
        Set<UUID> documentIds = new HashSet<>();
        for (DocumentSlot slot : documentSlots) {
            if (!slotTypes.add(slot.type()) || !documentIds.add(slot.document().documentId())) {
                throw new DomainException(ErrorCode.VALIDATION_FAILED, "Document slots and IDs must be unique");
            }
        }
        if (status == KycFileStatus.CERTIFIED || status == KycFileStatus.REJECTED) {
            if (confirmedIdentity == null || bondOpinion == null || bondOpinion.decision() == null) {
                throw new DomainException(ErrorCode.VALIDATION_FAILED, "Final KYC files require identity and decision");
            }
            if ((status == KycFileStatus.CERTIFIED) != (bondOpinion.decision() == BondDecision.CERTIFIED)) {
                throw new DomainException(ErrorCode.VALIDATION_FAILED, "File status and bond decision must agree");
            }
        }
    }

    public static KycFile open(
            UUID fileId,
            UUID memberId,
            String openedBySub,
            Instant at,
            ExtractionMode extractionMode,
            Collection<DocumentSlot> slots) {
        if (slots == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Document slots are required");
        }
        return new KycFile(
                fileId,
                memberId,
                KycFileStatus.OPEN,
                extractionMode,
                openedBySub,
                at,
                at,
                1,
                new ArrayList<>(slots),
                null,
                null);
    }

    public KycFile transitionToProcessing(Instant at) {
        requireStatus(KycFileStatus.OPEN);
        return copy(KycFileStatus.PROCESSING, at, documentSlots, confirmedIdentity, bondOpinion);
    }

    public KycFile replaceDocument(Document updatedDocument, Instant at) {
        if (status != KycFileStatus.OPEN && status != KycFileStatus.PROCESSING) {
            throw new DomainException(ErrorCode.KYC_FILE_NOT_READY, "Documents cannot change after review begins");
        }
        if (updatedDocument == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Document is required");
        }
        List<DocumentSlot> updatedSlots = new ArrayList<>(documentSlots);
        boolean found = false;
        for (int index = 0; index < updatedSlots.size(); index++) {
            DocumentSlot slot = updatedSlots.get(index);
            if (slot.document().documentId().equals(updatedDocument.documentId())) {
                if (slot.type() != updatedDocument.docType()) {
                    throw new DomainException(ErrorCode.VALIDATION_FAILED, "Document type cannot change");
                }
                updatedSlots.set(index, new DocumentSlot(slot.type(), updatedDocument));
                found = true;
                break;
            }
        }
        if (!found) {
            throw new DomainException(ErrorCode.NOT_FOUND, "Document does not belong to this KYC file");
        }
        return copy(status, at, updatedSlots, confirmedIdentity, bondOpinion);
    }

    public KycFile setUploadUrlExpiresAt(Instant expiresAt, Instant at) {
        List<DocumentSlot> updatedSlots = documentSlots.stream()
                .map(slot -> new DocumentSlot(slot.type(), slot.document().withUploadUrlExpiresAt(expiresAt)))
                .toList();
        return copy(status, at, updatedSlots, confirmedIdentity, bondOpinion);
    }

    public KycFile markReadyForReview(ExtractionMode mode, Instant at) {
        requireStatus(KycFileStatus.PROCESSING);
        if (documentSlots.stream().anyMatch(slot -> slot.document().status() != DocumentStatus.PROCESSED)) {
            throw new DomainException(ErrorCode.KYC_FILE_NOT_READY, "All document slots must be processed");
        }
        if (mode == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Extraction mode is required");
        }
        return copy(KycFileStatus.READY_FOR_REVIEW, at, documentSlots, confirmedIdentity, bondOpinion, mode);
    }

    public KycFile markReadyForManualReview(Instant at) {
        if (status != KycFileStatus.OPEN || extractionMode != ExtractionMode.MANUAL) {
            throw new DomainException(ErrorCode.KYC_FILE_NOT_READY, "Manual review is not available in this state");
        }
        if (documentSlots.stream().anyMatch(slot -> slot.document().status() != DocumentStatus.PROCESSED)) {
            throw new DomainException(ErrorCode.KYC_FILE_NOT_READY, "All document slots must be processed");
        }
        if (confirmedIdentity == null) {
            throw new DomainException(ErrorCode.IDENTITY_CONFIRMATION_REQUIRED, "Identity must be confirmed first");
        }
        return copy(KycFileStatus.READY_FOR_REVIEW, at, documentSlots, confirmedIdentity, bondOpinion);
    }

    public KycFile useTextOnlyExtraction(Instant at) {
        requireStatus(KycFileStatus.PROCESSING);
        if (extractionMode == ExtractionMode.AI_ASSISTED) {
            return copy(status, at, documentSlots, confirmedIdentity, bondOpinion, ExtractionMode.TEXT_ONLY);
        }
        return this;
    }

    public KycFile confirmExtractedFields(ExtractedFields fields, String actorSub, Instant at) {
        boolean readyForReview = status == KycFileStatus.READY_FOR_REVIEW;
        boolean manualCapture = status == KycFileStatus.OPEN && extractionMode == ExtractionMode.MANUAL;
        if (!readyForReview && !manualCapture) {
            throw new DomainException(
                    ErrorCode.KYC_FILE_NOT_READY, "Identity can only be confirmed during review or manual capture");
        }
        if (fields == null || !IdentityNumberRules.isValid(fields.idNumber())) {
            throw new DomainException(ErrorCode.IDENTITY_NUMBER_INVALID, "Ecuadorian identity number is invalid");
        }
        ConfirmedIdentity identity = ConfirmedIdentity.confirm(fields, actorSub, at);
        return copy(status, at, documentSlots, identity, bondOpinion);
    }

    public KycFile proposeBond(BondOpinion proposal, Instant at) {
        boolean readyForReview = status == KycFileStatus.READY_FOR_REVIEW;
        boolean manualCapture = status == KycFileStatus.OPEN && extractionMode == ExtractionMode.MANUAL;
        if (!readyForReview && !manualCapture) {
            throw new DomainException(ErrorCode.KYC_FILE_NOT_READY, "Bond proposal is not available in this state");
        }
        if (manualCapture && confirmedIdentity == null) {
            throw new DomainException(ErrorCode.IDENTITY_CONFIRMATION_REQUIRED, "Identity must be confirmed first");
        }
        if (bondOpinion != null && bondOpinion.decision() != null) {
            throw new DomainException(ErrorCode.BOND_ALREADY_DECIDED, "Bond opinion is final");
        }
        if (proposal == null || proposal.decision() != null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Only an undecided proposal can be attached");
        }
        return copy(status, at, documentSlots, confirmedIdentity, proposal);
    }

    public KycFile returnToManualCapture(Document failedDocument, Instant at) {
        if (failedDocument == null || failedDocument.status() != DocumentStatus.FAILED) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "A failed document is required");
        }
        KycFile updated = replaceDocument(failedDocument, at);
        return updated.copy(
                KycFileStatus.OPEN,
                at,
                updated.documentSlots,
                updated.confirmedIdentity,
                updated.bondOpinion,
                ExtractionMode.MANUAL);
    }

    public KycFile decideBond(BondDecision decision, String actorSub, Instant at) {
        requireStatus(KycFileStatus.READY_FOR_REVIEW);
        if (confirmedIdentity == null) {
            throw new DomainException(ErrorCode.IDENTITY_CONFIRMATION_REQUIRED, "Identity must be confirmed first");
        }
        if (bondOpinion == null) {
            throw new DomainException(ErrorCode.BOND_NOT_CERTIFIABLE, "A bond proposal is required before decision");
        }
        BondOpinion finalOpinion = bondOpinion.decide(decision, actorSub, at, true);
        KycFileStatus finalStatus =
                decision == BondDecision.CERTIFIED ? KycFileStatus.CERTIFIED : KycFileStatus.REJECTED;
        return copy(finalStatus, at, documentSlots, confirmedIdentity, finalOpinion);
    }

    public UUID kycFileId() {
        return fileId;
    }

    public List<Document> documents() {
        return documentSlots.stream().map(DocumentSlot::document).toList();
    }

    public ConfirmedIdentity identity() {
        return confirmedIdentity;
    }

    public BondOpinion opinion() {
        return bondOpinion;
    }

    private void requireStatus(KycFileStatus expected) {
        if (status != expected) {
            throw new DomainException(
                    ErrorCode.KYC_FILE_NOT_READY, "Cannot transition from " + status + "; expected " + expected);
        }
    }

    private KycFile copy(
            KycFileStatus newStatus,
            Instant at,
            List<DocumentSlot> newSlots,
            ConfirmedIdentity identity,
            BondOpinion opinion) {
        return copy(newStatus, at, newSlots, identity, opinion, extractionMode);
    }

    private KycFile copy(
            KycFileStatus newStatus,
            Instant at,
            List<DocumentSlot> newSlots,
            ConfirmedIdentity identity,
            BondOpinion opinion,
            ExtractionMode mode) {
        return new KycFile(
                fileId, memberId, newStatus, mode, openedBySub, openedAt, at, version + 1, newSlots, identity, opinion);
    }
}

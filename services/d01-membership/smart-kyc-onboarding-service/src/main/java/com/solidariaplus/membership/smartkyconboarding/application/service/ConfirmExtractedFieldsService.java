package com.solidariaplus.membership.smartkyconboarding.application.service;

import com.solidariaplus.membership.smartkyconboarding.application.command.ConfirmExtractedFieldsCommand;
import com.solidariaplus.membership.smartkyconboarding.application.command.ManualDocumentCaptureCommand;
import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ConfirmExtractedFieldsUseCase;
import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ActorRole;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondOpinion;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Document;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentStatus;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractedFields;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFileStatus;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.ClockPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.CurrentActorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.DocumentExtractionPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.IdGeneratorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepositoryPort;
import com.solidariaplus.membership.smartkyconboarding.domain.service.BondRuleEngine;
import com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileDomainService;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class ConfirmExtractedFieldsService implements ConfirmExtractedFieldsUseCase {
    private final KycFileDomainService kycFiles;
    private final KycFileRepositoryPort repository;
    private final DocumentExtractionPort extraction;
    private final BondRuleEngine bondRules;
    private final CurrentActorPort currentActor;
    private final ClockPort clock;
    private final IdGeneratorPort idGenerator;

    public ConfirmExtractedFieldsService(
            KycFileDomainService kycFiles,
            KycFileRepositoryPort repository,
            DocumentExtractionPort extraction,
            BondRuleEngine bondRules,
            CurrentActorPort currentActor,
            ClockPort clock,
            IdGeneratorPort idGenerator) {
        this.kycFiles = kycFiles;
        this.repository = repository;
        this.extraction = extraction;
        this.bondRules = bondRules;
        this.currentActor = currentActor;
        this.clock = clock;
        this.idGenerator = idGenerator;
    }

    @Override
    public KycFileDto confirm(
            UUID kycFileId,
            String names,
            String idNumber,
            Instant birthDate,
            Instant expiryDate,
            boolean checkDigitValid,
            String actorSub) {
        return confirm(new ConfirmExtractedFieldsCommand(
                kycFileId, names, idNumber, birthDate, expiryDate, checkDigitValid, actorSub));
    }

    @Override
    public KycFileDto confirm(ConfirmExtractedFieldsCommand command) {
        String subject = command.actorSub() == null
                ? currentActor.actorSub().orElseThrow(() -> new DomainException(ErrorCode.FORBIDDEN, "Actor required"))
                : command.actorSub();
        Instant at = clock.now();
        KycFile current = kycFiles.requireExists(command.kycFileId());
        ExtractedFields fields =
                new ExtractedFields(command.names(), command.idNumber(), command.birthDate(), command.expiryDate());
        KycFile confirmed = current.confirmExtractedFields(fields, subject, at);
        if (confirmed.extractionMode() == ExtractionMode.MANUAL) {
            confirmed = manuallyCompleteIdentitySlot(confirmed, fields, at);
        }

        return saveManualProgress(current, confirmed, at);
    }

    @Override
    public KycFileDto captureFailedDocument(ManualDocumentCaptureCommand command) {
        if (command == null || command.kycFileId() == null || command.documentId() == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Manual document capture is invalid");
        }
        String subject =
                currentActor.actorSub().orElseThrow(() -> new DomainException(ErrorCode.FORBIDDEN, "Actor required"));
        String actorRole = currentActor
                .actorRole()
                .orElseThrow(() -> new DomainException(ErrorCode.FORBIDDEN, "Actor role required"));
        if (subject.isBlank()
                || !ActorRole.TELLER.name().equals(actorRole)
                || (command.actorSub() != null && !subject.equals(command.actorSub()))) {
            throw new DomainException(ErrorCode.FORBIDDEN, "Only the authenticated teller may capture documents");
        }
        Instant at = clock.now();
        KycFile current = kycFiles.requireExists(command.kycFileId());
        if (current.status() != KycFileStatus.OPEN || current.extractionMode() != ExtractionMode.MANUAL) {
            throw new DomainException(ErrorCode.DOCUMENT_NOT_READY, "KYC file is not awaiting manual capture");
        }
        Document failed = current.documents().stream()
                .filter(document -> document.documentId().equals(command.documentId()))
                .findFirst()
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "Document not found in KYC file"));
        ExtractedFields fields =
                new ExtractedFields(command.names(), command.idNumber(), command.birthDate(), command.expiryDate());
        KycFile updated = current.replaceDocument(failed.manuallyProcess(fields, at), at);
        return saveManualProgress(current, updated, at);
    }

    private KycFileDto saveManualProgress(KycFile current, KycFile updated, Instant at) {
        boolean allDocumentsProcessed =
                updated.documents().stream().allMatch(document -> document.status() == DocumentStatus.PROCESSED);
        if (updated.status() == KycFileStatus.OPEN
                && updated.extractionMode() == ExtractionMode.MANUAL
                && allDocumentsProcessed) {
            KycFile ready = updated.markReadyForManualReview(at);
            KycReviewPreparation.PreparedReview prepared =
                    new KycReviewPreparation(extraction, bondRules, idGenerator).prepare(ready, at);
            return KycFileDtoMapper.from(
                    repository.saveReadyForReviewWithEvent(prepared.file(), prepared.event(), current.version()));
        }

        Optional<BondOpinion> manualProposal = manualProposal(updated, at);
        if (manualProposal.isPresent()) {
            updated = updated.proposeBond(manualProposal.get(), at);
        }
        return KycFileDtoMapper.from(repository.save(updated, current.version()));
    }

    private Optional<BondOpinion> manualProposal(KycFile file, Instant at) {
        if (file.extractionMode() != ExtractionMode.MANUAL) {
            return Optional.empty();
        }
        return file.documents().stream()
                .filter(document -> document.docType() == DocumentType.BOND_EVIDENCE)
                .filter(document -> document.s3Key() != null)
                .findFirst()
                .map(document -> extraction.assessBondEvidence(document.documentId(), document.s3Key()))
                .map(assessment -> bondRules.evaluate(
                        assessment.bondType(), Map.of(assessment.bondType(), assessment.outcome()), at));
    }

    private static KycFile manuallyCompleteIdentitySlot(KycFile file, ExtractedFields fields, Instant at) {
        return file.documents().stream()
                .filter(document -> document.docType() == DocumentType.IDENTITY_CARD_FRONT)
                .filter(document -> document.status() == DocumentStatus.FAILED)
                .findFirst()
                .map(document -> file.replaceDocument(document.manuallyProcess(fields, at), at))
                .orElse(file);
    }
}

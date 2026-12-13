package com.solidariaplus.membership.smartkyconboarding.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.event.BondCertified;
import com.solidariaplus.membership.smartkyconboarding.domain.event.BondRejected;
import com.solidariaplus.membership.smartkyconboarding.domain.event.KycDocumentAccessed;
import com.solidariaplus.membership.smartkyconboarding.domain.event.KycFileOpened;
import com.solidariaplus.membership.smartkyconboarding.domain.event.KycFileReady;
import com.solidariaplus.membership.smartkyconboarding.domain.model.AccessChannel;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ActorRole;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Audience;
import com.solidariaplus.membership.smartkyconboarding.domain.model.AuditRecord;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondDecision;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondEvidenceOutcome;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondOpinion;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondReasonCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ConfirmedIdentity;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Document;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentAccessAuthorization;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentMismatch;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentSlot;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentStatus;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractedFields;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.IdentityNumberRules;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFileStatus;
import com.solidariaplus.membership.smartkyconboarding.domain.model.UuidV7;
import com.solidariaplus.membership.smartkyconboarding.domain.service.BondRuleEngine;
import com.solidariaplus.membership.smartkyconboarding.domain.service.ExtractionCrossCheck;
import com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileFactory;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Focused business-rule tests for the pure domain. */
@DisplayName("KYC domain")
class DomainModelTest {
    private static final UUID FILE_ID = uuid("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90");
    private static final UUID MEMBER_ID = uuid("0192e7d1-5a6b-7c8d-9e0f-1a2b3c4d5e71");
    private static final UUID DOCUMENT_ID = uuid("0192e7d1-5a6b-7c8d-9e0f-1a2b3c4d5e72");
    private static final UUID EVENT_ID = uuid("0193a1e0-0a01-7b2c-8d3e-4f5a6b7c8d01");
    private static final UUID ACCESS_ID = uuid("0193a1e0-0b02-7b2c-8d3e-4f5a6b7c8d12");
    private static final Instant NOW = Instant.parse("2026-11-25T15:20:00Z");
    private static final ExtractedFields FIELDS =
            new ExtractedFields("Juan Pérez", "1710034065", NOW.minusSeconds(1_000_000), NOW.plusSeconds(1_000_000));

    @Test
    void fileMovesThroughEveryValidLifecycleStateAndBecomesImmutableAtFinality() {
        KycFile file = openFile(ExtractionMode.AI_ASSISTED);
        assertThat(file.status()).isEqualTo(KycFileStatus.OPEN);
        assertThat(file.version()).isEqualTo(1);

        file = file.transitionToProcessing(NOW.plusSeconds(1));
        assertThat(file.status()).isEqualTo(KycFileStatus.PROCESSING);
        Document processed = processingDocument()
                .markProcessed(FIELDS, Set.of(DocumentMismatch.NAME), 0.97, Set.of("worker-sub"), NOW.plusSeconds(2));
        file = file.replaceDocument(processed, NOW.plusSeconds(2))
                .markReadyForReview(ExtractionMode.AI_ASSISTED, NOW.plusSeconds(3));
        assertThat(file.status()).isEqualTo(KycFileStatus.READY_FOR_REVIEW);
        assertThat(file.documents()).containsExactly(processed);
        file = file.confirmExtractedFields(FIELDS, "teller-sub", NOW.plusSeconds(4));
        file = file.proposeBond(
                new BondRuleEngine()
                        .evaluate(
                                BondType.SAME_GUILD_OR_INSTITUTION,
                                Map.of(BondType.SAME_GUILD_OR_INSTITUTION, BondEvidenceOutcome.VERIFIED),
                                NOW.plusSeconds(5)),
                NOW.plusSeconds(5));
        file = file.decideBond(BondDecision.CERTIFIED, "board-sub", NOW.plusSeconds(6));

        assertThat(file.status()).isEqualTo(KycFileStatus.CERTIFIED);
        assertThat(file.status().isFinal()).isTrue();
        assertThat(file.version()).isEqualTo(7);
        KycFile finalFile = file;
        assertDomainError(() -> finalFile.transitionToProcessing(NOW.plusSeconds(7)), ErrorCode.KYC_FILE_NOT_READY);
    }

    @Test
    void rejectsInvalidFileTransitionsAndIncompleteReview() {
        KycFile file = openFile(ExtractionMode.AI_ASSISTED);
        assertDomainError(() -> file.markReadyForReview(ExtractionMode.AI_ASSISTED, NOW), ErrorCode.KYC_FILE_NOT_READY);
        assertDomainError(() -> file.confirmExtractedFields(FIELDS, "teller-sub", NOW), ErrorCode.KYC_FILE_NOT_READY);

        KycFile processing = file.transitionToProcessing(NOW.plusSeconds(1));
        assertDomainError(() -> processing.transitionToProcessing(NOW.plusSeconds(2)), ErrorCode.KYC_FILE_NOT_READY);
        assertDomainError(
                () -> processing.markReadyForReview(ExtractionMode.TEXT_ONLY, NOW.plusSeconds(2)),
                ErrorCode.KYC_FILE_NOT_READY);
        assertDomainError(
                () -> openFile(ExtractionMode.MANUAL)
                        .replaceDocument(
                                Document.awaitingUpload(
                                        uuid("0192e7d1-5a6b-7c8d-9e0f-1a2b3c4d5e73"), DocumentType.PORTRAIT),
                                NOW),
                ErrorCode.NOT_FOUND);
        assertDomainError(
                () -> new DocumentSlot(
                        DocumentType.PORTRAIT, Document.awaitingUpload(DOCUMENT_ID, DocumentType.IDENTITY_CARD_FRONT)),
                ErrorCode.VALIDATION_FAILED);
        assertDomainError(
                () -> KycFile.open(FILE_ID, MEMBER_ID, "teller-sub", NOW, ExtractionMode.MANUAL, List.of()),
                ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void enforcesDocumentRetryLimitAndDeadLetterOutcome() {
        Document document = Document.awaitingUpload(DOCUMENT_ID, DocumentType.IDENTITY_CARD_FRONT);
        assertDomainError(document::beginProcessing, ErrorCode.KYC_FILE_NOT_READY);
        document = uploadedDocument();
        for (int attempt = 1; attempt <= Document.MAX_ATTEMPTS; attempt++) {
            document = document.beginProcessing().markFailed();
            assertThat(document.attempts()).isEqualTo(attempt);
        }
        assertThat(document.deadLettered()).isTrue();
        Document exhausted = document;
        assertDomainError(exhausted::beginProcessing, ErrorCode.VALIDATION_FAILED);

        Document successful = processingDocument().markProcessed(FIELDS, Set.of(), null, Set.of(), NOW);
        assertThat(successful.status()).isEqualTo(DocumentStatus.PROCESSED);
        assertDomainError(successful::beginProcessing, ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void createsAllStandardSlotsWithUuidV7Identifiers() {
        java.util.concurrent.atomic.AtomicInteger id = new java.util.concurrent.atomic.AtomicInteger();
        KycFile file = new KycFileFactory(
                        () -> uuid(String.format("0192e7d1-5a6b-7c8d-9e0f-%012d", id.incrementAndGet())))
                .open(FILE_ID, MEMBER_ID, "teller-sub", NOW, ExtractionMode.AI_ASSISTED);
        assertThat(file.documentSlots()).extracting(DocumentSlot::type).containsExactly(DocumentType.values());
        assertThat(file.documents())
                .allSatisfy(
                        document -> assertThat(document.documentId().version()).isEqualTo(7));
    }

    @Test
    void crossChecksNovaLiteAndTextractFieldsWithoutLeakingValues() {
        ExtractedFields normalizedMatch =
                new ExtractedFields("  JUAN   PÉREZ ", "1710034065", FIELDS.birthDate(), FIELDS.expiryDate());
        assertThat(ExtractionCrossCheck.mismatches(FIELDS, normalizedMatch)).isEmpty();
        ExtractedFields mismatch = new ExtractedFields("Ana Pérez", "0102030400", NOW, NOW.plusSeconds(1));
        assertThat(ExtractionCrossCheck.mismatches(FIELDS, mismatch))
                .containsExactlyInAnyOrder(
                        DocumentMismatch.NAME,
                        DocumentMismatch.ID_NUMBER,
                        DocumentMismatch.BIRTH_DATE,
                        DocumentMismatch.EXPIRY_DATE);
    }

    @Test
    void extractionCrossCheckRejectsMissingExtractionResults() {
        assertDomainError(() -> ExtractionCrossCheck.mismatches(null, FIELDS), ErrorCode.VALIDATION_FAILED);
        assertDomainError(() -> ExtractionCrossCheck.mismatches(FIELDS, null), ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void permitsIdentityConfirmationOnlyForReviewOrManualCaptureAndValidatesCheckDigit() {
        KycFile manualFile = openFile(ExtractionMode.MANUAL);
        KycFile confirmed = manualFile.confirmExtractedFields(FIELDS, "teller-sub", NOW);
        assertThat(confirmed.confirmedIdentity()).isInstanceOf(ConfirmedIdentity.class);
        assertThat(confirmed.confirmedIdentity().checkDigitValid()).isTrue();

        ExtractedFields invalidId = new ExtractedFields("Juan Pérez", "1710034064", NOW, NOW.plusSeconds(10));
        assertDomainError(
                () -> manualFile.confirmExtractedFields(invalidId, "teller-sub", NOW),
                ErrorCode.IDENTITY_NUMBER_INVALID);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {
                "1234567890",
                "1710034064",
                "0010034065",
                "2510034065",
                "2910034061",
                "3110034067",
                "1760034065",
                "171003406",
                "17100340650",
                "17100340AB"
            })
    void rejectsInvalidEcuadorianIdentityNumbers(String number) {
        assertThat(IdentityNumberRules.isValid(number)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1710034065", "0102030400", "2410034066", "3050000003", "1750034066"})
    void acceptsValidEcuadorianIdentityNumbers(String number) {
        assertThat(IdentityNumberRules.isValid(number)).isTrue();
    }

    @Test
    void enforcesUuidVersionSevenForDomainIdentifiers() {
        assertThat(UuidV7.require(FILE_ID, "fileId")).isEqualTo(FILE_ID);
        assertDomainError(() -> UuidV7.require(UUID.randomUUID(), "fileId"), ErrorCode.VALIDATION_FAILED);
        assertDomainError(() -> UuidV7.require(null, "fileId"), ErrorCode.VALIDATION_FAILED);
    }

    @ParameterizedTest
    @MethodSource("bondEvidenceOutcomes")
    void deterministicallyMapsBondEvidenceToProposal(
            BondEvidenceOutcome outcome, BondDecision decision, List<BondReasonCode> reasons) {
        BondOpinion opinion =
                new BondRuleEngine().evaluate(BondType.COMMON_EMPLOYER, Map.of(BondType.COMMON_EMPLOYER, outcome), NOW);

        assertThat(opinion.proposal().bondType()).isEqualTo(BondType.COMMON_EMPLOYER);
        assertThat(opinion.proposal().proposedOutcome()).isEqualTo(decision);
        assertThat(opinion.reasonCodes()).containsExactlyElementsOf(reasons);
        assertThat(opinion.decision()).isNull();
    }

    static Stream<Arguments> bondEvidenceOutcomes() {
        return Stream.of(
                Arguments.of(BondEvidenceOutcome.VERIFIED, BondDecision.CERTIFIED, List.of()),
                Arguments.of(
                        BondEvidenceOutcome.MISSING, BondDecision.REJECTED, List.of(BondReasonCode.EVIDENCE_MISSING)),
                Arguments.of(
                        BondEvidenceOutcome.INCONSISTENT,
                        BondDecision.REJECTED,
                        List.of(BondReasonCode.EVIDENCE_INCONSISTENT)),
                Arguments.of(
                        BondEvidenceOutcome.TYPE_NOT_MET,
                        BondDecision.REJECTED,
                        List.of(BondReasonCode.BOND_TYPE_NOT_MET)),
                Arguments.of(
                        BondEvidenceOutcome.DOCUMENT_INVALID,
                        BondDecision.REJECTED,
                        List.of(BondReasonCode.DOCUMENT_INVALID)));
    }

    @Test
    void makesBondDecisionSingleAndFinalAndRequiresConfirmedIdentity() {
        BondOpinion opinion = new BondRuleEngine()
                .evaluate(BondType.FAMILY_GROUP, Map.of(BondType.FAMILY_GROUP, BondEvidenceOutcome.VERIFIED), NOW);
        assertDomainError(
                () -> opinion.decide(BondDecision.CERTIFIED, "board-sub", NOW, false),
                ErrorCode.IDENTITY_CONFIRMATION_REQUIRED);
        BondOpinion decided = opinion.decide(BondDecision.CERTIFIED, "board-sub", NOW, true);
        assertThat(decided.decision()).isEqualTo(BondDecision.CERTIFIED);
        assertDomainError(
                () -> decided.decide(BondDecision.REJECTED, "board-sub", NOW, true), ErrorCode.BOND_ALREADY_DECIDED);

        BondOpinion rejection = new BondRuleEngine()
                .evaluate(BondType.NEIGHBOURHOOD, Map.of(BondType.NEIGHBOURHOOD, BondEvidenceOutcome.MISSING), NOW);
        assertThat(rejection
                        .decide(BondDecision.REJECTED, "board-sub", NOW, true)
                        .reasonCodes())
                .containsExactly(BondReasonCode.EVIDENCE_MISSING);
    }

    @Test
    void canFinalizeARejectedBondAndDoesNotAllowFurtherChanges() {
        KycFile file = readyFile().confirmExtractedFields(FIELDS, "teller-sub", NOW.plusSeconds(4));
        BondOpinion proposal = new BondRuleEngine()
                .evaluate(
                        BondType.NEIGHBOURHOOD,
                        Map.of(BondType.NEIGHBOURHOOD, BondEvidenceOutcome.TYPE_NOT_MET),
                        NOW.plusSeconds(5));
        KycFile rejected = file.proposeBond(proposal, NOW.plusSeconds(5))
                .decideBond(BondDecision.REJECTED, "board-sub", NOW.plusSeconds(6));

        assertThat(rejected.status()).isEqualTo(KycFileStatus.REJECTED);
        assertThat(rejected.bondOpinion().decision()).isEqualTo(BondDecision.REJECTED);
        assertDomainError(
                () -> rejected.decideBond(BondDecision.CERTIFIED, "board-sub", NOW.plusSeconds(7)),
                ErrorCode.KYC_FILE_NOT_READY);
    }

    @Test
    void allowsAuditedReadAccessAfterFileFinality() {
        KycFile certified = readyFile()
                .confirmExtractedFields(FIELDS, "teller-sub", NOW.plusSeconds(4))
                .proposeBond(
                        new BondRuleEngine()
                                .evaluate(
                                        BondType.COMMON_EMPLOYER,
                                        Map.of(BondType.COMMON_EMPLOYER, BondEvidenceOutcome.VERIFIED),
                                        NOW.plusSeconds(5)),
                        NOW.plusSeconds(5))
                .decideBond(BondDecision.CERTIFIED, "board-sub", NOW.plusSeconds(6));

        assertThat(DocumentAccessAuthorization.authorize(
                                certified,
                                DOCUMENT_ID,
                                "teller-sub",
                                ActorRole.TELLER,
                                AccessChannel.GRAPHQL,
                                null,
                                NOW.plusSeconds(7),
                                ACCESS_ID,
                                EVENT_ID)
                        .accessRecord()
                        .documentId())
                .isEqualTo(DOCUMENT_ID);
    }

    @Test
    void createsAccessRecordAndPiiFreeAuditEventAsOneDomainResult() {
        KycFile ready = readyFile();
        DocumentAccessAuthorization authorization = DocumentAccessAuthorization.authorize(
                ready,
                DOCUMENT_ID,
                "opaque-subject",
                ActorRole.TELLER,
                AccessChannel.GRAPHQL,
                null,
                NOW,
                ACCESS_ID,
                EVENT_ID);

        assertThat(authorization.accessRecord().documentId()).isEqualTo(DOCUMENT_ID);
        assertThat(authorization.event()).isInstanceOf(KycDocumentAccessed.class);
        assertThat(authorization.event().auditRecord().entityId()).isEqualTo(FILE_ID);
        assertThat(authorization.event().auditRecord().recordId())
                .isEqualTo(authorization.accessRecord().accessId());
        assertThat(authorization.event().auditRecord().actorSub()).isEqualTo("opaque-subject");
        assertThat(authorization.event().auditRecord().action()).isEqualTo("KYC_DOCUMENT_ACCESSED");
        assertThat(authorization.event().getClass().getRecordComponents())
                .extracting(component -> component.getName())
                .doesNotContain("names", "idNumber", "birthDate", "expiryDate");

        AuditRecord auditRecord = authorization.event().auditRecord();
        AuditRecord unrelatedAuditRecord = new AuditRecord(
                EVENT_ID,
                auditRecord.recordType(),
                auditRecord.action(),
                auditRecord.actorSub(),
                auditRecord.actorRole(),
                auditRecord.entityType(),
                auditRecord.entityId(),
                auditRecord.outcome(),
                auditRecord.occurredAt());
        assertDomainError(
                () -> new DocumentAccessAuthorization(
                        authorization.accessRecord(), new KycDocumentAccessed(EVENT_ID, unrelatedAuditRecord)),
                ErrorCode.ACCESS_RECORD_FAILED);
    }

    @Test
    void accessRequiresProcessedDocumentAndValidSupervisionGrant() {
        KycFile file = openFile(ExtractionMode.AI_ASSISTED);
        assertDomainError(
                () -> DocumentAccessAuthorization.authorize(
                        file,
                        DOCUMENT_ID,
                        "teller",
                        ActorRole.TELLER,
                        AccessChannel.GRAPHQL,
                        null,
                        NOW,
                        ACCESS_ID,
                        EVENT_ID),
                ErrorCode.DOCUMENT_NOT_READY);

        KycFile ready = readyFile();
        assertDomainError(
                () -> DocumentAccessAuthorization.authorize(
                        ready,
                        DOCUMENT_ID,
                        "supervisor",
                        ActorRole.SUPERVISOR,
                        AccessChannel.GRPC,
                        null,
                        NOW,
                        ACCESS_ID,
                        EVENT_ID),
                ErrorCode.SUPERVISION_GRANT_INVALID);
    }

    @Test
    void createsImmutablePiiFreeLifecycleEvents() {
        KycFileOpened opened = new KycFileOpened(EVENT_ID, FILE_ID, MEMBER_ID, NOW);
        KycFileReady ready =
                new KycFileReady(EVENT_ID, FILE_ID, MEMBER_ID, ExtractionMode.TEXT_ONLY, NOW, Audience.TELLER);
        BondCertified certified = new BondCertified(EVENT_ID, MEMBER_ID, FILE_ID, BondType.NEIGHBOURHOOD, NOW);
        BondRejected rejected = new BondRejected(EVENT_ID, MEMBER_ID, FILE_ID, BondReasonCode.EVIDENCE_MISSING, NOW);

        assertThat(opened.occurredAt()).isEqualTo(NOW);
        assertThat(ready.readyAt()).isEqualTo(NOW);
        assertThat(certified.decidedAt()).isEqualTo(NOW);
        assertThat(rejected.decidedAt()).isEqualTo(NOW);
        assertThat(ready.getClass().getRecordComponents())
                .extracting(component -> component.getName())
                .doesNotContain("names", "idNumber", "birthDate", "expiryDate");
    }

    @Test
    void exposesStableTypedErrorCodes() {
        assertThat(ErrorCode.NOT_FOUND.code()).isEqualTo("NOT_FOUND");
        assertThat(ErrorCode.CONCURRENT_MODIFICATION.code()).isEqualTo("CONCURRENT_MODIFICATION");
        assertThat(ErrorCode.IDENTITY_NUMBER_INVALID.code()).isEqualTo("IDENTITY_NUMBER_INVALID");
        assertThat(new DomainException(ErrorCode.ACCESS_RECORD_FAILED, "audit failed").errorCode())
                .isEqualTo(ErrorCode.ACCESS_RECORD_FAILED);
    }

    private static KycFile readyFile() {
        KycFile file = openFile(ExtractionMode.AI_ASSISTED).transitionToProcessing(NOW.plusSeconds(1));
        Document processed = processingDocument().markProcessed(FIELDS, Set.of(), 0.99, Set.of(), NOW.plusSeconds(2));
        return file.replaceDocument(processed, NOW.plusSeconds(2))
                .markReadyForReview(ExtractionMode.AI_ASSISTED, NOW.plusSeconds(3));
    }

    private static Document processingDocument() {
        return uploadedDocument().beginProcessing();
    }

    private static Document uploadedDocument() {
        return Document.awaitingUpload(DOCUMENT_ID, DocumentType.IDENTITY_CARD_FRONT)
                .recordUpload("files/kyc/document", "version-1", "a".repeat(64), NOW.plusSeconds(300));
    }

    private static KycFile openFile(ExtractionMode mode) {
        DocumentSlot slot = new DocumentSlot(
                DocumentType.IDENTITY_CARD_FRONT,
                Document.awaitingUpload(DOCUMENT_ID, DocumentType.IDENTITY_CARD_FRONT));
        return KycFile.open(FILE_ID, MEMBER_ID, "teller-sub", NOW, mode, List.of(slot));
    }

    private static void assertDomainError(
            org.assertj.core.api.ThrowableAssert.ThrowingCallable operation, ErrorCode code) {
        assertThatThrownBy(operation)
                .isInstanceOfSatisfying(
                        DomainException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(code));
    }

    private static UUID uuid(String value) {
        return UUID.fromString(value);
    }
}

package com.solidariaplus.membership.smartkyconboarding.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.solidariaplus.membership.smartkyconboarding.application.command.DecideBondCommand;
import com.solidariaplus.membership.smartkyconboarding.application.command.ManualDocumentCaptureCommand;
import com.solidariaplus.membership.smartkyconboarding.application.command.ProcessUploadedDocumentCommand;
import com.solidariaplus.membership.smartkyconboarding.application.command.RevokeSessionCommand;
import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import com.solidariaplus.membership.smartkyconboarding.application.dto.ProcessUploadedDocumentDto;
import com.solidariaplus.membership.smartkyconboarding.application.observability.KycMetrics;
import com.solidariaplus.membership.smartkyconboarding.application.query.GetKycFileQuery;
import com.solidariaplus.membership.smartkyconboarding.application.query.ListSupervisionKycFilesQuery;
import com.solidariaplus.membership.smartkyconboarding.application.query.RequestDocumentDownloadQuery;
import com.solidariaplus.membership.smartkyconboarding.application.service.ConfirmExtractedFieldsService;
import com.solidariaplus.membership.smartkyconboarding.application.service.DecideBondService;
import com.solidariaplus.membership.smartkyconboarding.application.service.GetKycFileService;
import com.solidariaplus.membership.smartkyconboarding.application.service.ListSupervisionKycFilesService;
import com.solidariaplus.membership.smartkyconboarding.application.service.OpenKycFileService;
import com.solidariaplus.membership.smartkyconboarding.application.service.ProcessUploadedDocumentService;
import com.solidariaplus.membership.smartkyconboarding.application.service.RequestDocumentDownloadService;
import com.solidariaplus.membership.smartkyconboarding.application.service.RevokeSessionService;
import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.event.KycFileReady;
import com.solidariaplus.membership.smartkyconboarding.domain.model.AccessChannel;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondDecision;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondEvidenceOutcome;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Document;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentStatus;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractedFields;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFileStatus;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.AuditRecordOutboxPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.ClockPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.CurrentActorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.DocumentExtractionPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.DocumentStoragePresignPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.IdGeneratorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepositoryPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.SessionRevocation;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.SessionRevocationPort;
import com.solidariaplus.membership.smartkyconboarding.domain.service.BondRuleEngine;
import com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileDomainService;
import com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileFactory;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class KycApplicationServicesTest {
    private static final Instant NOW = Instant.parse("2026-11-25T15:20:00Z");
    private static final Instant URL_EXPIRY = NOW.plus(Duration.ofMinutes(5));
    private static final String CHECKSUM = "a".repeat(64);
    private static final ExtractedFields FIELDS =
            new ExtractedFields("Juan Pérez", "1710034065", NOW.minusSeconds(1_000_000), NOW.plusSeconds(1_000_000));

    private final TestIdGenerator ids = new TestIdGenerator();
    private final ClockPort clock = () -> NOW;
    private final MemoryKycRepository repository = new MemoryKycRepository();
    private final DocumentStoragePresignPort storage = org.mockito.Mockito.mock(DocumentStoragePresignPort.class);
    private final DocumentExtractionPort extraction = org.mockito.Mockito.mock(DocumentExtractionPort.class);
    private final CurrentActorPort currentActor = org.mockito.Mockito.mock(CurrentActorPort.class);
    private final KycMetrics metrics = org.mockito.Mockito.mock(KycMetrics.class);
    private final AuditRecordOutboxPort auditOutbox = org.mockito.Mockito.mock(AuditRecordOutboxPort.class);
    private final SessionRevocationPort sessionRevocations = org.mockito.Mockito.mock(SessionRevocationPort.class);
    private final KycFileDomainService domain = new KycFileDomainService(repository);

    @BeforeEach
    void setUp() {
        when(currentActor.actorSub()).thenReturn(Optional.of("staff-sub"));
        when(currentActor.actorRole()).thenReturn(Optional.of("BOARD"));
        when(storage.uploadedMetadata(anyString()))
                .thenReturn(new DocumentStoragePresignPort.UploadedDocumentMetadata("version-1", CHECKSUM));
        when(storage.presignUpload(any(), any(), any())).thenAnswer(invocation -> {
            repository.operations.add("presign");
            return URI.create("https://upload.example.test/put");
        });
        when(storage.presignDownload(any(), any())).thenReturn(URI.create("https://download.example.test/get"));
        when(extraction.isNovaLiteAvailable()).thenReturn(true);
        when(extraction.isRekognitionAvailable()).thenReturn(true);
        when(extraction.extractWithTextract(any(), any())).thenReturn(FIELDS);
        when(extraction.extractWithNovaLite(any(), any(), any())).thenReturn(FIELDS);
        when(extraction.compareFaces(any(), any(), any())).thenReturn(0.98);
        when(extraction.assessBondEvidence(any(), any()))
                .thenReturn(new DocumentExtractionPort.BondEvidenceAssessment(
                        BondType.COMMON_EMPLOYER, BondEvidenceOutcome.VERIFIED));
    }

    @Test
    void openPersistsFourSlotsBeforePresigningFiveMinutePutUrls() {
        OpenKycFileService service = new OpenKycFileService(
                ids, new KycFileFactory(ids), domain, repository, storage, clock, currentActor, metrics);

        KycFileDto result = service.open(TestIds.next(), ExtractionMode.AI_ASSISTED.name(), null);

        assertThat(result.documents()).hasSize(4);
        assertThat(result.documents()).allSatisfy(document -> {
            assertThat(document.uploadUrl()).isEqualTo("https://upload.example.test/put");
            assertThat(document.uploadUrlExpiresAt()).isEqualTo(URL_EXPIRY);
        });
        assertThat(repository.operations)
                .containsExactly("save-new", "presign", "presign", "presign", "presign", "save");
        verify(storage, times(4)).presignUpload(any(), any(), eq(Duration.ofMinutes(5)));
    }

    @Test
    void processingUsesContractJobIdAndAtomicallyPublishesReadyFileAndEvent() {
        KycFile file = fileWithAllProcessedExcept(ExtractionMode.AI_ASSISTED, DocumentType.BOND_EVIDENCE);
        repository.put(file);
        ProcessUploadedDocumentService service = processService();
        ProcessUploadedDocumentCommand command = command(file, DocumentType.BOND_EVIDENCE);

        ProcessUploadedDocumentDto result = service.process(command);

        assertThat(result.outcome()).isEqualTo(ProcessUploadedDocumentDto.Outcome.READY_FOR_REVIEW);
        assertThat(result.kycFile().status()).isEqualTo(KycFileStatus.READY_FOR_REVIEW.name());
        assertThat(result.kycFile().opinion()).isNotNull();
        assertThat(repository.readyEvent).isNotNull();
        assertThat(repository.readyEvent.kycFileId()).isEqualTo(file.fileId());
        assertThat(repository.claimedJobs).contains(command.jobId());
    }

    @Test
    void duplicateUploadedJobIsSuppressedBeforeCallingStorageOrExtraction() {
        KycFile file = fileWithAllProcessed(ExtractionMode.AI_ASSISTED);
        repository.put(file);

        ProcessUploadedDocumentDto result = processService().process(command(file, DocumentType.BOND_EVIDENCE));

        assertThat(result.outcome()).isEqualTo(ProcessUploadedDocumentDto.Outcome.DUPLICATE_SUPPRESSED);
        verifyNoInteractions(storage, extraction);
    }

    @Test
    void repeatedKycDocumentUploadedJobIdIsSuppressedAtTheAtomicClaim() {
        KycFile file = fileWithAllProcessedExcept(ExtractionMode.AI_ASSISTED, DocumentType.PORTRAIT);
        repository.put(file);
        ProcessUploadedDocumentCommand command = command(file, DocumentType.PORTRAIT);
        repository.claimedJobs.add(command.jobId());

        ProcessUploadedDocumentDto result = processService().process(command);

        assertThat(result.outcome()).isEqualTo(ProcessUploadedDocumentDto.Outcome.DUPLICATE_SUPPRESSED);
        verify(storage).uploadedMetadata(command.objectKey());
        verifyNoInteractions(extraction);
    }

    @Test
    void bedrockFailureFallsBackToTextractAndTextOnlyMode() {
        KycFile file = fileWithAllProcessedExcept(ExtractionMode.AI_ASSISTED, DocumentType.IDENTITY_CARD_FRONT);
        repository.put(file);
        when(extraction.extractWithNovaLite(any(), any(), any())).thenThrow(new IllegalStateException("unavailable"));

        ProcessUploadedDocumentDto result = processService().process(command(file, DocumentType.IDENTITY_CARD_FRONT));

        assertThat(result.outcome()).isEqualTo(ProcessUploadedDocumentDto.Outcome.READY_FOR_REVIEW);
        assertThat(result.kycFile().extractionMode()).isEqualTo(ExtractionMode.TEXT_ONLY.name());
        verify(extraction, never()).compareFaces(any(), any(), any());
        verify(metrics).documentProcessed(ExtractionMode.TEXT_ONLY, true);
        verify(metrics).documentProcessingDuration(Duration.ZERO);
    }

    @Test
    void openBedrockCircuitFallsBackWithoutCallingNovaLite() {
        KycFile file = fileWithAllProcessedExcept(ExtractionMode.AI_ASSISTED, DocumentType.IDENTITY_CARD_FRONT);
        repository.put(file);
        when(extraction.isNovaLiteAvailable()).thenReturn(false);

        ProcessUploadedDocumentDto result = processService().process(command(file, DocumentType.IDENTITY_CARD_FRONT));

        assertThat(result.outcome()).isEqualTo(ProcessUploadedDocumentDto.Outcome.READY_FOR_REVIEW);
        assertThat(result.kycFile().extractionMode()).isEqualTo(ExtractionMode.TEXT_ONLY.name());
        verify(extraction, never()).extractWithNovaLite(any(), any(), any());
    }

    @Test
    void rekognitionFailureFallsBackToTextractForPortrait() {
        KycFile file = fileWithAllProcessedExcept(ExtractionMode.AI_ASSISTED, DocumentType.PORTRAIT);
        repository.put(file);
        when(extraction.compareFaces(any(), any(), any())).thenThrow(new IllegalStateException("unavailable"));

        ProcessUploadedDocumentDto result = processService().process(command(file, DocumentType.PORTRAIT));

        assertThat(result.outcome()).isEqualTo(ProcessUploadedDocumentDto.Outcome.READY_FOR_REVIEW);
        assertThat(result.kycFile().extractionMode()).isEqualTo(ExtractionMode.TEXT_ONLY.name());
        assertThat(result.kycFile().documents())
                .filteredOn(document -> document.docType().equals(DocumentType.PORTRAIT.name()))
                .allSatisfy(document -> assertThat(document.faceSimilarity()).isNull());
    }

    @Test
    void textractFailureRecordsManualFallbackAndDoesNotLoseUploadedDocument() {
        KycFile file = fileWithAllProcessedExcept(ExtractionMode.AI_ASSISTED, DocumentType.IDENTITY_CARD_FRONT);
        repository.put(file);
        when(extraction.extractWithTextract(any(), any())).thenThrow(new IllegalStateException("unavailable"));

        ProcessUploadedDocumentDto result = processService().process(command(file, DocumentType.IDENTITY_CARD_FRONT));

        assertThat(result.outcome()).isEqualTo(ProcessUploadedDocumentDto.Outcome.MANUAL_CAPTURE_REQUIRED);
        assertThat(result.kycFile().status()).isEqualTo(KycFileStatus.OPEN.name());
        assertThat(result.kycFile().extractionMode()).isEqualTo(ExtractionMode.MANUAL.name());
        assertThat(result.kycFile().documents())
                .filteredOn(document -> document.docType().equals(DocumentType.IDENTITY_CARD_FRONT.name()))
                .allSatisfy(document -> {
                    assertThat(document.status()).isEqualTo(DocumentStatus.FAILED.name());
                    assertThat(document.s3Key()).isNotBlank();
                });
        verify(metrics).documentProcessed(ExtractionMode.MANUAL, true);
    }

    @Test
    void confirmExtractedFieldsValidatesEcuadorianIdAndRecomputesManualProposal() {
        KycFile manualFile = manualFileWithFailedIdentityAndUploadedBondEvidence();
        repository.put(manualFile);
        ConfirmExtractedFieldsService service = new ConfirmExtractedFieldsService(
                domain, repository, extraction, new BondRuleEngine(), currentActor, clock, ids);

        KycFileDto result = service.confirm(
                manualFile.fileId(),
                FIELDS.names(),
                FIELDS.idNumber(),
                FIELDS.birthDate(),
                FIELDS.expiryDate(),
                true,
                "teller-sub");

        assertThat(result.identity()).isNotNull();
        assertThat(result.identity().idNumber()).isEqualTo(FIELDS.idNumber());
        assertThat(result.opinion()).isNotNull();
        assertThat(result.opinion().proposal()).isEqualTo(BondType.COMMON_EMPLOYER.name());
        assertThatThrownBy(() -> service.confirm(
                        manualFile.fileId(),
                        FIELDS.names(),
                        "0000000000",
                        FIELDS.birthDate(),
                        FIELDS.expiryDate(),
                        true,
                        "teller-sub"))
                .isInstanceOf(DomainException.class)
                .extracting(exception -> ((DomainException) exception).errorCode())
                .isEqualTo(ErrorCode.IDENTITY_NUMBER_INVALID);
    }

    @Test
    void manualFallbackDocumentsOfEveryTypeCanBeCapturedBeforeReview() {
        KycFile file = manualFileWithAllFailedDocuments();
        repository.put(file);
        when(currentActor.actorRole()).thenReturn(Optional.of("TELLER"));
        ConfirmExtractedFieldsService service = new ConfirmExtractedFieldsService(
                domain, repository, extraction, new BondRuleEngine(), currentActor, clock, ids);

        service.confirm(
                file.fileId(),
                FIELDS.names(),
                FIELDS.idNumber(),
                FIELDS.birthDate(),
                FIELDS.expiryDate(),
                true,
                "staff-sub");
        KycFileDto result = null;
        for (Document document : file.documents()) {
            if (document.docType() != DocumentType.IDENTITY_CARD_FRONT) {
                result = service.captureFailedDocument(new ManualDocumentCaptureCommand(
                        file.fileId(),
                        document.documentId(),
                        FIELDS.names(),
                        FIELDS.idNumber(),
                        FIELDS.birthDate(),
                        FIELDS.expiryDate(),
                        "staff-sub"));
            }
        }

        assertThat(result).isNotNull();
        assertThat(result.status()).isEqualTo(KycFileStatus.READY_FOR_REVIEW.name());
        assertThat(repository.readyEvent).isNotNull();
    }

    @Test
    void decideBondAtomicallyPersistsOnlyOneFinalDecision() {
        KycFile file = readyFile();
        repository.put(file);
        DecideBondService service = decideService();

        KycFileDto result = service.decide(new DecideBondCommand(
                file.fileId(), BondType.COMMON_EMPLOYER.name(), BondDecision.CERTIFIED.name(), List.of(), "board-sub"));

        assertThat(result.status()).isEqualTo(KycFileStatus.CERTIFIED.name());
        assertThat(repository.decisionEvent).isNotNull();
        assertThat(repository.decisionAudit).isNotNull();
        assertThatThrownBy(() -> service.decide(new DecideBondCommand(
                        file.fileId(),
                        BondType.COMMON_EMPLOYER.name(),
                        BondDecision.REJECTED.name(),
                        List.of("OTHER"),
                        "board-sub")))
                .isInstanceOf(DomainException.class)
                .extracting(exception -> ((DomainException) exception).errorCode())
                .isEqualTo(ErrorCode.BOND_ALREADY_DECIDED);
    }

    @Test
    void concurrentFinalDecisionConflictIsReportedAsAlreadyDecided() {
        KycFile file = readyFile();
        repository.put(file);
        repository.conflictAfterDecisionWrite = true;
        DecideBondService service = decideService();

        assertThatThrownBy(() -> service.decide(new DecideBondCommand(
                        file.fileId(),
                        BondType.COMMON_EMPLOYER.name(),
                        BondDecision.CERTIFIED.name(),
                        List.of(),
                        "board-sub")))
                .isInstanceOf(DomainException.class)
                .extracting(exception -> ((DomainException) exception).errorCode())
                .isEqualTo(ErrorCode.BOND_ALREADY_DECIDED);
    }

    @Test
    void getKycFileMapsTheExistingAggregate() {
        KycFile file = fileWithAllProcessed(ExtractionMode.TEXT_ONLY);
        repository.put(file);

        KycFileDto result = new GetKycFileService(domain, currentActor, clock).get(file.fileId(), "staff-sub", "BOARD");

        assertThat(result.kycFileId()).isEqualTo(file.fileId());
        assertThat(result.documents()).hasSize(4);
    }

    @Test
    void getKycFileRequiresAValidGrantForMs16Supervision() {
        KycFile file = fileWithAllProcessed(ExtractionMode.TEXT_ONLY);
        repository.put(file);
        when(currentActor.actorSub()).thenReturn(Optional.of("supervisor-sub"));
        when(currentActor.actorRole()).thenReturn(Optional.of("SUPERVISOR"));
        GetKycFileService service = new GetKycFileService(domain, currentActor, clock);

        assertThatThrownBy(() -> service.get(
                        new GetKycFileQuery(file.fileId(), "supervisor-sub", "SUPERVISOR", "invalid-grant")))
                .isInstanceOf(DomainException.class)
                .extracting(exception -> ((DomainException) exception).errorCode())
                .isEqualTo(ErrorCode.SUPERVISION_GRANT_INVALID);

        when(currentActor.hasValidSupervisionGrant("supervisor-sub", "valid-grant", file.memberId(), NOW))
                .thenReturn(true);
        KycFileDto result =
                service.get(new GetKycFileQuery(file.fileId(), "supervisor-sub", "SUPERVISOR", "valid-grant"));

        assertThat(result.kycFileId()).isEqualTo(file.fileId());
    }

    @Test
    void externalConsultantMustUseAValidGrantForKycFileRead() {
        KycFile file = fileWithAllProcessed(ExtractionMode.TEXT_ONLY);
        repository.put(file);
        when(currentActor.actorRole()).thenReturn(Optional.of("EXTERNAL_CONSULTANT"));
        GetKycFileService service = new GetKycFileService(domain, currentActor, clock);

        assertThatThrownBy(() -> service.get(
                        new GetKycFileQuery(file.fileId(), "staff-sub", "EXTERNAL_CONSULTANT", "grant-opaque")))
                .isInstanceOf(DomainException.class)
                .extracting(exception -> ((DomainException) exception).errorCode())
                .isEqualTo(ErrorCode.SUPERVISION_GRANT_INVALID);

        when(currentActor.hasValidSupervisionGrant("staff-sub", "grant-opaque", file.memberId(), NOW))
                .thenReturn(true);
        assertThat(service.get(new GetKycFileQuery(file.fileId(), "staff-sub", "EXTERNAL_CONSULTANT", "grant-opaque"))
                        .kycFileId())
                .isEqualTo(file.fileId());
    }

    @Test
    void getKycFileRejectsActorRoleOutsideTheReviewBoundary() {
        KycFile file = fileWithAllProcessed(ExtractionMode.TEXT_ONLY);
        repository.put(file);
        when(currentActor.actorRole()).thenReturn(Optional.of("ADMIN"));

        assertThatThrownBy(() ->
                        new GetKycFileService(domain, currentActor, clock).get(file.fileId(), "staff-sub", "ADMIN"))
                .isInstanceOf(DomainException.class)
                .extracting(exception -> ((DomainException) exception).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    void getKycFileDoesNotTrustSuppliedActorWhenAuthenticationIsMissing() {
        KycFile file = fileWithAllProcessed(ExtractionMode.TEXT_ONLY);
        repository.put(file);
        when(currentActor.actorSub()).thenReturn(Optional.empty());
        when(currentActor.actorRole()).thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                        new GetKycFileService(domain, currentActor, clock).get(file.fileId(), "spoofed-sub", "BOARD"))
                .isInstanceOf(DomainException.class)
                .extracting(exception -> ((DomainException) exception).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    void supervisionListAppliesDateAndPageFilters() {
        KycFile first = openFile(ExtractionMode.TEXT_ONLY, NOW.minusSeconds(600));
        KycFile second = openFile(ExtractionMode.TEXT_ONLY, NOW.minusSeconds(300));
        KycFile outsideRange = openFile(ExtractionMode.TEXT_ONLY, NOW.minusSeconds(1_200));
        repository.put(first);
        repository.put(second);
        repository.put(outsideRange);

        KycFileDto.ListPage page = new ListSupervisionKycFilesService(repository)
                .list(new ListSupervisionKycFilesQuery("supervisor-sub", NOW.minusSeconds(900), NOW, 0, 1));

        assertThat(page.totalCount()).isEqualTo(2);
        assertThat(page.content()).extracting(KycFileDto::kycFileId).containsExactly(first.fileId());
        assertThat(page.nextPageToken()).isNotBlank();
    }

    @Test
    void supervisionListValidatesGrantAndFiltersBeforePagination() {
        KycFile matching = openFile(ExtractionMode.TEXT_ONLY, NOW.minusSeconds(600));
        KycFile anotherMember = openFile(ExtractionMode.TEXT_ONLY, NOW.minusSeconds(300));
        repository.put(matching);
        repository.put(anotherMember);
        when(currentActor.hasValidSupervisionGrant(eq("staff-sub"), eq("grant-opaque"), any(Instant.class)))
                .thenReturn(true);
        ListSupervisionKycFilesService service = new ListSupervisionKycFilesService(repository, currentActor);

        KycFileDto.ListPage page = service.list(new ListSupervisionKycFilesQuery(
                "staff-sub", "grant-opaque", matching.memberId(), "OPEN", null, null, 0, 1));

        assertThat(page.totalCount()).isEqualTo(1);
        assertThat(page.content()).extracting(KycFileDto::kycFileId).containsExactly(matching.fileId());
        assertThat(repository.lastSupervision).isEqualTo("grant-opaque");
        verify(currentActor).hasValidSupervisionGrant(eq("staff-sub"), eq("grant-opaque"), any(Instant.class));
    }

    @Test
    void supervisionListRejectsInvalidGrantBeforeQueryingRepository() {
        ListSupervisionKycFilesService service = new ListSupervisionKycFilesService(repository, currentActor);

        assertThatThrownBy(() -> service.list(
                        new ListSupervisionKycFilesQuery("staff-sub", "invalid-grant", null, null, null, null, 0, 20)))
                .isInstanceOf(DomainException.class)
                .extracting(exception -> ((DomainException) exception).errorCode())
                .isEqualTo(ErrorCode.SUPERVISION_GRANT_INVALID);
        assertThat(repository.lastSupervision).isNull();
    }

    @Test
    void failedAuditPersistenceNeverRequestsDownloadPresign() {
        KycFile file = fileWithAllProcessed(ExtractionMode.TEXT_ONLY);
        repository.put(file);
        doThrow(new DomainException(ErrorCode.ACCESS_RECORD_FAILED, "audit unavailable"))
                .when(auditOutbox)
                .append(any());
        RequestDocumentDownloadService service =
                new RequestDocumentDownloadService(repository, auditOutbox, storage, ids, currentActor, clock, metrics);
        UUID documentId = file.documents().getFirst().documentId();

        assertThatThrownBy(() -> service.request(new RequestDocumentDownloadQuery(
                        documentId, "board-sub", "BOARD", AccessChannel.GRAPHQL, null)))
                .isInstanceOf(DomainException.class)
                .extracting(exception -> ((DomainException) exception).errorCode())
                .isEqualTo(ErrorCode.ACCESS_RECORD_FAILED);
        verify(auditOutbox).append(any());
        verify(storage, never()).presignDownload(any(), any());
        verify(metrics).accessRecordFailed();
    }

    @Test
    void grpcDownloadRequiresAValidatedGrantBoundToTheAuthenticatedActorAndMember() {
        KycFile file = fileWithAllProcessed(ExtractionMode.TEXT_ONLY);
        repository.put(file);
        UUID documentId = file.documents().getFirst().documentId();
        RequestDocumentDownloadService service =
                new RequestDocumentDownloadService(repository, auditOutbox, storage, ids, currentActor, clock, metrics);

        assertThatThrownBy(() -> service.request(new RequestDocumentDownloadQuery(
                        documentId, "staff-sub", "BOARD", AccessChannel.GRPC, "invalid-grant")))
                .isInstanceOf(DomainException.class)
                .extracting(exception -> ((DomainException) exception).errorCode())
                .isEqualTo(ErrorCode.SUPERVISION_GRANT_INVALID);
        verifyNoInteractions(auditOutbox);
        verify(storage, never()).presignDownload(any(), any());

        when(currentActor.hasValidSupervisionGrant("staff-sub", "valid-grant", file.memberId(), NOW))
                .thenReturn(true);
        assertThatCode(() -> service.request(new RequestDocumentDownloadQuery(
                        documentId, "staff-sub", "BOARD", AccessChannel.GRPC, "valid-grant")))
                .doesNotThrowAnyException();
    }

    @Test
    void revokeSessionRecordsTheCloudEventIdentityAndSatisfiesSynchronousPortContract() {
        RevokeSessionService service = new RevokeSessionService(sessionRevocations);
        UUID eventId = TestIds.next();
        UUID sessionId = TestIds.next();

        assertThatCode(() -> service.revoke(new RevokeSessionCommand(
                        eventId, "opaque-subject", sessionId, "SESSION", "SIGN_OUT", NOW, NOW.plusSeconds(600))))
                .doesNotThrowAnyException();

        ArgumentCaptor<SessionRevocation> revocation = ArgumentCaptor.forClass(SessionRevocation.class);
        verify(sessionRevocations).recordRevocation(revocation.capture());
        assertThat(revocation.getValue().eventId()).isEqualTo(eventId);
        assertThat(revocation.getValue().reason()).isEqualTo(SessionRevocation.Reason.SIGN_OUT);
    }

    private ProcessUploadedDocumentService processService() {
        return new ProcessUploadedDocumentService(
                domain, repository, storage, extraction, new BondRuleEngine(), ids, clock, metrics);
    }

    private DecideBondService decideService() {
        return new DecideBondService(domain, repository, ids, currentActor, clock, metrics);
    }

    private static ProcessUploadedDocumentCommand command(KycFile file, DocumentType type) {
        Document document = file.documents().stream()
                .filter(candidate -> candidate.docType() == type)
                .findFirst()
                .orElseThrow();
        return new ProcessUploadedDocumentCommand(
                TestIds.next(), file.fileId(), document.documentId(), type, "object-" + document.documentId(), NOW);
    }

    private static KycFile openFile(ExtractionMode mode) {
        return openFile(mode, NOW);
    }

    private static KycFile openFile(ExtractionMode mode, Instant openedAt) {
        List<com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentSlot> slots =
                EnumSet.allOf(DocumentType.class).stream()
                        .map(type -> new com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentSlot(
                                type, Document.awaitingUpload(TestIds.next(), type)))
                        .toList();
        return KycFile.open(TestIds.next(), TestIds.next(), "opener-sub", openedAt, mode, slots)
                .setUploadUrlExpiresAt(openedAt.plus(Duration.ofMinutes(5)), openedAt.plusSeconds(1));
    }

    private static KycFile fileWithAllProcessedExcept(ExtractionMode mode, DocumentType unprocessed) {
        KycFile file = openFile(mode);
        for (Document document : file.documents()) {
            if (document.docType() != unprocessed) {
                file = file.replaceDocument(processed(document), NOW.plusSeconds(2));
            }
        }
        return file;
    }

    private static KycFile fileWithAllProcessed(ExtractionMode mode) {
        KycFile file = openFile(mode);
        for (Document document : file.documents()) {
            file = file.replaceDocument(processed(document), NOW.plusSeconds(2));
        }
        return file;
    }

    private static Document processed(Document document) {
        return document.recordUpload(
                        "object-" + document.documentId(), "version-" + document.documentId(), CHECKSUM, URL_EXPIRY)
                .beginProcessing()
                .markProcessed(FIELDS, Set.of(), null, Set.of(), NOW.plusSeconds(3));
    }

    private static KycFile readyFile() {
        KycFile file = fileWithAllProcessed(ExtractionMode.AI_ASSISTED).transitionToProcessing(NOW.plusSeconds(4));
        file = file.markReadyForReview(ExtractionMode.AI_ASSISTED, NOW.plusSeconds(5));
        file = file.confirmExtractedFields(FIELDS, "teller-sub", NOW.plusSeconds(6));
        return file.proposeBond(
                new BondRuleEngine()
                        .evaluate(
                                BondType.COMMON_EMPLOYER,
                                Map.of(BondType.COMMON_EMPLOYER, BondEvidenceOutcome.VERIFIED),
                                NOW.plusSeconds(7)),
                NOW.plusSeconds(7));
    }

    private static KycFile manualFileWithFailedIdentityAndUploadedBondEvidence() {
        KycFile file = openFile(ExtractionMode.AI_ASSISTED);
        Document identity = find(file, DocumentType.IDENTITY_CARD_FRONT)
                .recordUpload("identity-object", "identity-version", CHECKSUM, URL_EXPIRY)
                .beginProcessing()
                .markFailed();
        file = file.transitionToProcessing(NOW.plusSeconds(2))
                .replaceDocument(identity, NOW.plusSeconds(3))
                .returnToManualCapture(identity, NOW.plusSeconds(4));
        Document bond = find(file, DocumentType.BOND_EVIDENCE)
                .recordUpload("bond-object", "bond-version", CHECKSUM, URL_EXPIRY)
                .beginProcessing()
                .markFailed();
        return file.replaceDocument(bond, NOW.plusSeconds(5));
    }

    private static KycFile manualFileWithAllFailedDocuments() {
        KycFile file = openFile(ExtractionMode.AI_ASSISTED);
        Document identity = find(file, DocumentType.IDENTITY_CARD_FRONT)
                .recordUpload("identity-object", "identity-version", CHECKSUM, URL_EXPIRY)
                .beginProcessing()
                .markFailed();
        file = file.transitionToProcessing(NOW.plusSeconds(2))
                .replaceDocument(identity, NOW.plusSeconds(3))
                .returnToManualCapture(identity, NOW.plusSeconds(4));
        for (Document document : file.documents()) {
            if (document.docType() != DocumentType.IDENTITY_CARD_FRONT) {
                Document failed = document.recordUpload(
                                "object-" + document.documentId(),
                                "version-" + document.documentId(),
                                CHECKSUM,
                                URL_EXPIRY)
                        .beginProcessing()
                        .markFailed();
                file = file.replaceDocument(failed, NOW.plusSeconds(5));
            }
        }
        return file;
    }

    private static Document find(KycFile file, DocumentType type) {
        return file.documents().stream()
                .filter(document -> document.docType() == type)
                .findFirst()
                .orElseThrow();
    }

    private static final class TestIdGenerator implements IdGeneratorPort {
        @Override
        public UUID newUuidV7() {
            return TestIds.next();
        }
    }

    private static final class TestIds {
        private static final AtomicLong NEXT = new AtomicLong(100);

        private static UUID next() {
            return UUID.fromString("0193a1e0-0a01-7b2c-8d3e-%012x".formatted(NEXT.incrementAndGet()));
        }
    }

    private static final class MemoryKycRepository implements KycFileRepositoryPort {
        private final Map<UUID, KycFile> files = new HashMap<>();
        private final Set<UUID> claimedJobs = new HashSet<>();
        private final List<String> operations = new ArrayList<>();
        private String lastSupervision;
        private KycFileReady readyEvent;
        private com.solidariaplus.membership.smartkyconboarding.domain.event.DomainEvent decisionEvent;
        private com.solidariaplus.membership.smartkyconboarding.domain.model.AuditRecord decisionAudit;
        private boolean conflictAfterDecisionWrite;

        @Override
        public KycFile saveNewFileWithSlots(KycFile file) {
            operations.add("save-new");
            if (files.putIfAbsent(file.fileId(), file) != null) {
                throw new DomainException(ErrorCode.KYC_FILE_ALREADY_OPEN, "KYC file already exists");
            }
            return file;
        }

        @Override
        public KycFile save(KycFile file, int expectedVersion) {
            operations.add("save");
            ensureVersion(file, expectedVersion);
            files.put(file.fileId(), file);
            return file;
        }

        @Override
        public Optional<KycFile> findById(UUID fileId) {
            return Optional.ofNullable(files.get(fileId));
        }

        @Override
        public Optional<KycFile> findByDocumentId(UUID documentId) {
            return files.values().stream()
                    .filter(file -> file.documents().stream()
                            .anyMatch(document -> document.documentId().equals(documentId)))
                    .findFirst();
        }

        @Override
        public boolean existsById(UUID fileId) {
            return files.containsKey(fileId);
        }

        @Override
        public boolean claimUploadedDocument(UUID jobId, KycFile processingFile, int expectedVersion) {
            if (!claimedJobs.add(jobId)) {
                return false;
            }
            ensureVersion(processingFile, expectedVersion);
            files.put(processingFile.fileId(), processingFile);
            return true;
        }

        @Override
        public KycFile saveReadyForReviewWithEvent(KycFile file, KycFileReady event, int expectedVersion) {
            ensureVersion(file, expectedVersion);
            files.put(file.fileId(), file);
            readyEvent = event;
            return file;
        }

        @Override
        public KycFile saveDecisionWithEvents(
                KycFile file,
                com.solidariaplus.membership.smartkyconboarding.domain.event.DomainEvent event,
                com.solidariaplus.membership.smartkyconboarding.domain.model.AuditRecord auditRecord,
                int expectedVersion) {
            ensureVersion(file, expectedVersion);
            files.put(file.fileId(), file);
            decisionEvent = event;
            decisionAudit = auditRecord;
            if (conflictAfterDecisionWrite) {
                conflictAfterDecisionWrite = false;
                throw new DomainException(ErrorCode.CONCURRENT_MODIFICATION, "Concurrent final decision");
            }
            return file;
        }

        @Override
        public KycFilePage findForSupervision(
                String supervision,
                Instant fromInclusive,
                Instant toExclusive,
                UUID memberId,
                String status,
                int page,
                int pageSize) {
            lastSupervision = supervision;
            List<KycFile> matches = files.values().stream()
                    .filter(file -> fromInclusive == null || !file.openedAt().isBefore(fromInclusive))
                    .filter(file -> toExclusive == null || file.openedAt().isBefore(toExclusive))
                    .filter(file -> memberId == null || memberId.equals(file.memberId()))
                    .filter(file ->
                            status == null || status.equals(file.status().name()))
                    .sorted(Comparator.comparing(KycFile::openedAt))
                    .toList();
            int start = Math.min(page * pageSize, matches.size());
            int end = Math.min(start + pageSize, matches.size());
            List<KycFile> content = new ArrayList<>(matches.subList(start, end));
            String nextToken = end < matches.size() ? Integer.toString(page + 1) : null;
            return new KycFilePage(content, matches.size(), nextToken);
        }

        private void put(KycFile file) {
            files.put(file.fileId(), file);
        }

        private void ensureVersion(KycFile file, int expectedVersion) {
            KycFile current = files.get(file.fileId());
            if (current == null || current.version() != expectedVersion) {
                throw new DomainException(ErrorCode.CONCURRENT_MODIFICATION, "KYC file version changed");
            }
        }
    }
}

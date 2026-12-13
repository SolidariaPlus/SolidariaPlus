package com.solidariaplus.membership.smartkyconboarding.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.event.BondCertified;
import com.solidariaplus.membership.smartkyconboarding.domain.event.KycDocumentAccessed;
import com.solidariaplus.membership.smartkyconboarding.domain.model.AccessChannel;
import com.solidariaplus.membership.smartkyconboarding.domain.model.AccessRecord;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ActorRole;
import com.solidariaplus.membership.smartkyconboarding.domain.model.AuditRecord;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondDecision;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondOpinion;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondProposal;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ConfirmedIdentity;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Document;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentAccessAuthorization;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentSlot;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentStatus;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractedFields;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFileStatus;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.EncryptionService;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.encryption.FieldEncryptionAdapter;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbIndex;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.PageIterable;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactWriteItemsEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoDbKycFileAdapterTest {
    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final UUID FILE_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90");
    private static final UUID MEMBER_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a91");

    private final DynamoDbEnhancedClient enhancedClient = mock(DynamoDbEnhancedClient.class);
    private final DynamoDbTable<KycFileEntity> table = mock(DynamoDbTable.class);
    private final DynamoDbIndex<KycFileEntity> gsi1 = mock(DynamoDbIndex.class);
    private final DynamoDbIndex<KycFileEntity> gsi2 = mock(DynamoDbIndex.class);
    private final AtomicReference<TransactWriteItemsEnhancedRequest> transaction = new AtomicReference<>();
    private DynamoDbKycFileAdapter adapter;

    @BeforeEach
    @SuppressWarnings({"unchecked", "rawtypes"})
    void setUp() {
        when(enhancedClient.table(anyString(), any(TableSchema.class))).thenReturn(table);
        when(table.tableSchema()).thenReturn(TableSchema.fromBean(KycFileEntity.class));
        when(table.index("GSI1")).thenReturn(gsi1);
        when(table.index("GSI2")).thenReturn(gsi2);
        doAnswer(invocation -> {
                    transaction.set(invocation.getArgument(0));
                    return null;
                })
                .when(enhancedClient)
                .transactWriteItems(any(TransactWriteItemsEnhancedRequest.class));
        adapter = new DynamoDbKycFileAdapter(
                enhancedClient, plainEncryption(), mock(FieldEncryptionAdapter.class), "smart-kyc-onboarding");
    }

    @Test
    void accessPattern1CreatesFileAndFourSlotsInOneConditionalTransaction() {
        adapter.saveNewFileWithSlots(openFile());

        assertThat(transaction.get().transactWriteItems()).hasSize(5);
        assertThat(transaction.get().transactWriteItems())
                .allSatisfy(item -> assertThat(item.put().conditionExpression()).contains("attribute_not_exists"));
    }

    @Test
    void accessPattern1CancellationRollsBackAndMapsToTypedConflict() {
        when(enhancedClient.transactWriteItems(any(TransactWriteItemsEnhancedRequest.class)))
                .thenThrow(TransactionCanceledException.builder()
                        .message("conditional failure")
                        .build());

        assertThatThrownBy(() -> adapter.saveNewFileWithSlots(openFile()))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(ErrorCode.KYC_FILE_ALREADY_OPEN));
    }

    @Test
    void accessPattern6CommitsAccessRecordAndAuditOutboxTogether() {
        adapter.append(authorization());

        assertThat(transaction.get().transactWriteItems()).hasSize(2);
        assertThat(transaction.get().transactWriteItems())
                .allSatisfy(item -> assertThat(item.put().conditionExpression()).contains("attribute_not_exists"));
        assertThat(transaction.get().transactWriteItems().stream()
                        .map(item -> item.put().item().get("entity").s())
                        .toList())
                .containsExactlyInAnyOrder("AccessRecord", "Outbox");
    }

    @Test
    void accessPattern7UpdatesOpinionAndMetaConditionallyAndEmitsEventAtomically() {
        KycFile certified = readyFile().decideBond(BondDecision.CERTIFIED, "board-sub", NOW.plusSeconds(60));
        BondCertified event = new BondCertified(
                uuid("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a94"),
                MEMBER_ID,
                FILE_ID,
                BondType.NEIGHBOURHOOD,
                NOW.plusSeconds(60));
        AuditRecord audit = new AuditRecord(
                uuid("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a95"),
                "ACTION",
                "BOND_CERTIFIED",
                "board-sub",
                ActorRole.BOARD,
                "KycFile",
                FILE_ID,
                "SUCCESS",
                NOW.plusSeconds(60));

        adapter.saveDecisionWithEvents(certified, event, audit, readyFile().version());

        var writes = transaction.get().transactWriteItems();
        assertThat(writes).hasSize(3);
        assertThat(writes.stream().filter(item -> item.update() != null)).hasSize(2);
        assertThat(writes.stream()
                        .filter(item -> item.update() != null)
                        .map(item -> item.update().conditionExpression())
                        .toList())
                .anySatisfy(expression -> assertThat(expression).contains("attribute_not_exists(decision)"))
                .anySatisfy(expression -> assertThat(expression).contains("version = :expected"));
        assertThat(writes.stream().filter(item -> item.put() != null)).hasSize(1);
    }

    @Test
    void accessPattern8QueriesAccessItemsByFileAndAccessSortPrefix() {
        KycFileEntity access = KycFileItemMapper.base(
                "FILE#" + FILE_ID,
                "ACCESS#" + NOW + "#" + uuid("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a95"),
                "AccessRecord");
        when(table.query(any(QueryEnhancedRequest.class))).thenReturn(pages(List.of(access)));

        List<KycFileEntity> results = adapter.findAccessRecordItems(FILE_ID);

        assertThat(results).containsExactly(access);
        org.mockito.ArgumentCaptor<QueryEnhancedRequest> request =
                org.mockito.ArgumentCaptor.forClass(QueryEnhancedRequest.class);
        org.mockito.Mockito.verify(table).query(request.capture());
        assertThat(request.getValue().queryConditional()).isNotNull();
    }

    @Test
    void accessPatterns2Through4UseFilePartitionAndSparseGsiKeys() {
        KycFileEntity meta =
                new KycFileItemMapper(plainEncryption(), mock(FieldEncryptionAdapter.class)).fileMeta(readyFile());
        KycFileEntity document = new KycFileItemMapper(plainEncryption(), mock(FieldEncryptionAdapter.class))
                .document(readyFile(), readyFile().documents().getFirst());

        assertThat(meta.getPk()).isEqualTo("FILE#" + FILE_ID);
        assertThat(meta.getGsi1pk()).isEqualTo("MEMBER#" + MEMBER_ID);
        assertThat(meta.getGsi1sk()).startsWith("FILE#");
        assertThat(meta.getGsi2pk()).isEqualTo("STATUS#READY_FOR_REVIEW");
        assertThat(meta.getGsi2sk()).isEqualTo(readyFile().updatedAt().toString());
        assertThat(document.getGsi1pk()).isEqualTo("DOCUMENT#" + document.getDocumentId());
    }

    @Test
    void accessPattern5ConditionsTheDocumentUpdateOnItsProcessingState() {
        KycFile file = openFile();
        KycFile processing = file.transitionToProcessing(NOW.plusSeconds(1));
        Document processingDocument = processing
                .documents()
                .getFirst()
                .recordUpload(
                        "files/" + FILE_ID + "/" + file.documents().getFirst().documentId(),
                        "version-1",
                        "a".repeat(64),
                        NOW.plusSeconds(300))
                .beginProcessing();
        processing = processing.replaceDocument(processingDocument, NOW.plusSeconds(1));
        adapter.claimUploadedDocument(uuid("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a96"), processing, file.version());

        var update = transaction.get().transactWriteItems().stream()
                .filter(item -> item.update() != null)
                .findFirst()
                .orElseThrow()
                .update();
        assertThat(update.conditionExpression()).contains("attribute_not_exists(jobId)", "#status");
        assertThat(update.expressionAttributeValues().values())
                .extracting(value -> value.s())
                .contains("AWAITING_UPLOAD", "FAILED");
    }

    private static KycFile openFile() {
        List<DocumentSlot> slots = new ArrayList<>();
        int suffix = 2;
        for (DocumentType type : DocumentType.values()) {
            UUID documentId = UUID.fromString(String.format("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b%04d", suffix++));
            slots.add(new DocumentSlot(type, Document.awaitingUpload(documentId, type)));
        }
        return KycFile.open(FILE_ID, MEMBER_ID, "teller-sub", NOW, ExtractionMode.MANUAL, slots);
    }

    private static KycFile readyFile() {
        ExtractedFields fields = new ExtractedFields(
                "ANA PÉREZ",
                "1710034065",
                Instant.parse("1990-01-02T00:00:00Z"),
                Instant.parse("2030-01-02T00:00:00Z"));
        Document processed = new Document(
                uuid("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a97"),
                DocumentType.IDENTITY_CARD_FRONT,
                DocumentStatus.PROCESSED,
                "files/" + FILE_ID + "/document",
                "version-1",
                "a".repeat(64),
                NOW.plusSeconds(300),
                fields,
                Set.of(),
                null,
                Set.of(),
                1,
                NOW);
        return new KycFile(
                FILE_ID,
                MEMBER_ID,
                KycFileStatus.READY_FOR_REVIEW,
                ExtractionMode.AI_ASSISTED,
                "teller-sub",
                NOW,
                NOW,
                3,
                List.of(new DocumentSlot(DocumentType.IDENTITY_CARD_FRONT, processed)),
                ConfirmedIdentity.confirm(fields, "board-sub", NOW),
                BondOpinion.proposed(
                        new BondProposal(BondType.NEIGHBOURHOOD, BondDecision.CERTIFIED), "1.0", List.of(), NOW));
    }

    private static DocumentAccessAuthorization authorization() {
        UUID documentId = uuid("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a98");
        UUID accessId = uuid("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a99");
        AccessRecord access = new AccessRecord(
                accessId, FILE_ID, documentId, "teller-sub", ActorRole.TELLER, AccessChannel.GRAPHQL, null, NOW);
        AuditRecord audit = new AuditRecord(
                accessId,
                "ACCESS",
                "KYC_DOCUMENT_ACCESSED",
                "teller-sub",
                ActorRole.TELLER,
                "KycFile",
                FILE_ID,
                "SUCCESS",
                NOW);
        return new DocumentAccessAuthorization(
                access, new KycDocumentAccessed(uuid("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a9a"), audit));
    }

    private static UUID uuid(String value) {
        return UUID.fromString(value);
    }

    private static EncryptionService plainEncryption() {
        return new EncryptionService() {
            @Override
            public byte[] encrypt(KycFile file, byte[] plaintext) {
                return plaintext;
            }

            @Override
            public byte[] decrypt(KycFile file, byte[] ciphertext) {
                return ciphertext;
            }
        };
    }

    private static PageIterable<KycFileEntity> pages(List<KycFileEntity> items) {
        Page<KycFileEntity> page =
                Page.builder(KycFileEntity.class).items(items).build();
        return PageIterable.create((software.amazon.awssdk.core.pagination.sync.SdkIterable<Page<KycFileEntity>>)
                () -> List.of(page).iterator());
    }
}

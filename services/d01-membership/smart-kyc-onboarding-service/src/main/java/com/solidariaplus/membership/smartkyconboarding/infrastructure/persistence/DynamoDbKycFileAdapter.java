package com.solidariaplus.membership.smartkyconboarding.infrastructure.persistence;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.event.DomainEvent;
import com.solidariaplus.membership.smartkyconboarding.domain.event.KycFileReady;
import com.solidariaplus.membership.smartkyconboarding.domain.model.AuditRecord;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Document;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFileStatus;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.AuditRecordOutboxPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.EncryptionService;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycEventOutboxPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepositoryPort;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.encryption.FieldEncryptionAdapter;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.pagination.sync.SdkIterable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbIndex;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.PutItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactUpdateItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactWriteItemsEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/** D-01 aggregate repository. All aggregate/outbox writes are single-table transactions. */
@Component
@Profile("!test")
public class DynamoDbKycFileAdapter implements KycFileRepositoryPort, KycEventOutboxPort, AuditRecordOutboxPort {
    static final String DEFAULT_TABLE = "smart-kyc-onboarding";
    static final long OUTBOX_TTL_SECONDS = 7L * 24 * 60 * 60;

    private final DynamoDbTable<KycFileEntity> table;
    private final DynamoDbIndex<KycFileEntity> gsi1;
    private final DynamoDbIndex<KycFileEntity> gsi2;
    private final DynamoDbEnhancedClient enhancedClient;
    private final KycFileItemMapper mapper;

    public DynamoDbKycFileAdapter(
            DynamoDbEnhancedClient enhancedClient,
            EncryptionService encryption,
            FieldEncryptionAdapter fieldEncryption,
            @Value("${app.persistence.table:smart-kyc-onboarding}") String tableName) {
        this.enhancedClient = enhancedClient;
        this.table = enhancedClient.table(tableName, TableSchema.fromBean(KycFileEntity.class));
        this.gsi1 = table.index("GSI1");
        this.gsi2 = table.index("GSI2");
        this.mapper = new KycFileItemMapper(encryption, fieldEncryption);
    }

    /** D-01 AP1: create META and initial DOC# rows atomically; reject any existing key. */
    @Override
    public KycFile saveNewFileWithSlots(KycFile file) {
        var transaction = TransactWriteItemsEnhancedRequest.builder();
        mapper.fileItems(file).forEach(row -> transaction.addPutItem(table, putIf(row, "attribute_not_exists(PK)")));
        transact(transaction.build(), ErrorCode.KYC_FILE_ALREADY_OPEN, "KYC file already exists");
        return file;
    }

    /** D-01 AP5: finalize a document only when its prior state is PROCESSING. */
    @Override
    public KycFile save(KycFile file, int expectedVersion) {
        var transaction = TransactWriteItemsEnhancedRequest.builder();
        KycFile current = findById(file.fileId())
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "KYC file not found"));
        Map<UUID, Document> previousDocuments =
                current.documents().stream().collect(Collectors.toMap(Document::documentId, value -> value));
        List<KycFileEntity> rows = mapper.fileItems(file);
        for (KycFileEntity row : rows) {
            if (KycFileItemMapper.FILE_ENTITY.equals(row.getEntity())) {
                transaction.addPutItem(
                        table, putIf(row, "version = :expected", Map.of(":expected", number(expectedVersion))));
            } else if (KycFileItemMapper.DOCUMENT_ENTITY.equals(row.getEntity())) {
                Document document = file.documents().stream()
                        .filter(value -> value.documentId().toString().equals(row.getDocumentId()))
                        .findFirst()
                        .orElseThrow();
                Document previous = previousDocuments.get(document.documentId());
                if (previous != null
                        && previous.status().name().equals("PROCESSING")
                        && document.status().name().equals("PROCESSED")) {
                    transaction.addUpdateItem(
                            table, updateIf(row, "#status = :processing", Map.of(":processing", string("PROCESSING"))));
                } else {
                    transaction.addPutItem(table, row);
                }
            } else {
                transaction.addPutItem(table, row);
            }
        }
        transact(transaction.build(), ErrorCode.CONCURRENT_MODIFICATION, "KYC file changed concurrently");
        return file;
    }

    /** D-01 AP2: strongly consistent base-table query for PK=FILE#id. */
    @Override
    public Optional<KycFile> findById(UUID fileId) {
        List<KycFileEntity> rows = collect(table.query(QueryEnhancedRequest.builder()
                        .queryConditional(QueryConditional.keyEqualTo(
                                Key.builder().partitionValue("FILE#" + fileId).build()))
                        .consistentRead(true)
                        .build()))
                .stream()
                .filter(row -> row.getEntity() != null)
                .toList();
        return Optional.ofNullable(mapper.toDomain(rows));
    }

    /** D-01 AP3: document lookup shares GSI1 with member-indexed file rows. */
    @Override
    public Optional<KycFile> findByDocumentId(UUID documentId) {
        List<KycFileEntity> documents = collect(gsi1.query(QueryConditional.keyEqualTo(
                        Key.builder().partitionValue("DOCUMENT#" + documentId).build())))
                .stream()
                .filter(row -> KycFileItemMapper.DOCUMENT_ENTITY.equals(row.getEntity()))
                .toList();
        if (documents.isEmpty()) {
            return Optional.empty();
        }
        return findById(UUID.fromString(documents.getFirst().getFileId()));
    }

    @Override
    public boolean existsById(UUID fileId) {
        return table.getItem(Key.builder()
                        .partitionValue("FILE#" + fileId)
                        .sortValue("META")
                        .build())
                != null;
    }

    @Override
    public boolean claimUploadedDocument(UUID jobId, KycFile processingFile, int expectedVersion) {
        KycFileEntity meta = mapper.fileMeta(processingFile);
        KycFileEntity document = processingFile.documents().stream()
                .filter(value -> value.status().name().equals("PROCESSING"))
                .map(value -> mapper.document(processingFile, value))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Claim requires a processing document"));
        document.setJobId(jobId.toString());
        var transaction = TransactWriteItemsEnhancedRequest.builder()
                .addPutItem(table, putIf(meta, "version = :expected", Map.of(":expected", number(expectedVersion))))
                .addUpdateItem(
                        table,
                        TransactUpdateItemEnhancedRequest.builder(KycFileEntity.class)
                                .item(document)
                                .ignoreNulls(true)
                                .conditionExpression(condition(
                                        "attribute_not_exists(jobId) AND (#status = :awaiting OR #status = :failed)",
                                        Map.of("#status", "status"),
                                        Map.of(
                                                ":awaiting", string("AWAITING_UPLOAD"),
                                                ":failed", string("FAILED"))))
                                .build())
                .build();
        try {
            return writeTransaction(transaction);
        } catch (ConditionalCheckFailedException | TransactionCanceledException duplicateOrRacedClaim) {
            return false;
        }
    }

    @Override
    public KycFile saveReadyForReviewWithEvent(KycFile file, KycFileReady event, int expectedVersion) {
        var transaction = TransactWriteItemsEnhancedRequest.builder();
        for (KycFileEntity row : mapper.fileItems(file)) {
            if (KycFileItemMapper.FILE_ENTITY.equals(row.getEntity())) {
                transaction.addPutItem(
                        table, putIf(row, "version = :expected", Map.of(":expected", number(expectedVersion))));
            } else {
                transaction.addPutItem(table, row);
            }
        }
        transaction.addPutItem(table, putIf(outbox(event, null), "attribute_not_exists(PK)"));
        transact(transaction.build(), ErrorCode.CONCURRENT_MODIFICATION, "KYC file changed concurrently");
        return file;
    }

    /** D-01 AP7: final opinion, versioned META (sparse GSI2 removal), event and audit are atomic. */
    @Override
    public KycFile saveDecisionWithEvents(
            KycFile file, DomainEvent event, AuditRecord auditRecord, int expectedVersion) {
        var transaction = TransactWriteItemsEnhancedRequest.builder();
        transaction.addUpdateItem(
                table,
                updateIf(mapper.fileMeta(file), "version = :expected", Map.of(":expected", number(expectedVersion))));
        transaction.addUpdateItem(
                table, updateIf(mapper.opinion(file, file.bondOpinion()), "attribute_not_exists(decision)", Map.of()));
        transaction.addPutItem(table, putIf(outbox(event, auditRecord), "attribute_not_exists(PK)"));
        transact(transaction.build(), ErrorCode.CONCURRENT_MODIFICATION, "KYC decision was already recorded");
        return file;
    }

    /** D-01 AP4: READY_FOR_REVIEW files are queried from sparse GSI2 in openedAt order. */
    @Override
    public KycFilePage findForSupervision(
            String supervision,
            Instant fromInclusive,
            Instant toExclusive,
            UUID memberId,
            String status,
            int page,
            int pageSize) {
        // D-01 AP4: the review queue (sparse GSI2) is served oldest first; other listings stay newest first.
        boolean reviewQueue =
                memberId == null && KycFileStatus.READY_FOR_REVIEW.name().equals(status);
        List<KycFileEntity> candidateRows;
        if (memberId != null) {
            candidateRows = collect(gsi1.query(QueryConditional.keyEqualTo(
                            Key.builder().partitionValue("MEMBER#" + memberId).build())))
                    .stream()
                    .filter(row -> KycFileItemMapper.FILE_ENTITY.equals(row.getEntity()))
                    .toList();
        } else if (status != null && KycFileStatus.READY_FOR_REVIEW.name().equals(status)) {
            candidateRows = collect(gsi2.query(QueryConditional.keyEqualTo(Key.builder()
                            .partitionValue("STATUS#READY_FOR_REVIEW")
                            .build())))
                    .stream()
                    .filter(row -> KycFileItemMapper.FILE_ENTITY.equals(row.getEntity()))
                    .toList();
        } else {
            candidateRows = collect(table.scan()).stream()
                    .filter(row -> KycFileItemMapper.FILE_ENTITY.equals(row.getEntity()))
                    .toList();
        }
        List<KycFile> files = candidateRows.stream()
                .filter(row -> status == null || status.equals(row.getStatus()))
                .filter(row -> fromInclusive == null
                        || !Instant.parse(row.getOpenedAt()).isBefore(fromInclusive))
                .filter(row ->
                        toExclusive == null || Instant.parse(row.getOpenedAt()).isBefore(toExclusive))
                .map(row -> findById(UUID.fromString(row.getFileId())).orElse(null))
                .filter(java.util.Objects::nonNull)
                .sorted(
                        reviewQueue
                                ? Comparator.comparing(KycFile::openedAt)
                                : Comparator.comparing(KycFile::openedAt).reversed())
                .toList();
        int start = Math.min(page * pageSize, files.size());
        int end = Math.min(start + pageSize, files.size());
        String next = end < files.size() ? Integer.toString(page + 1) : null;
        return new KycFilePage(files.subList(start, end), files.size(), next);
    }

    /** D-01 access pattern 8: access history for a file, newest/oldest ordered by the range key. */
    List<KycFileEntity> findAccessRecordItems(UUID fileId) {
        return table
                .query(QueryEnhancedRequest.builder()
                        .queryConditional(QueryConditional.sortBeginsWith(Key.builder()
                                .partitionValue("FILE#" + fileId)
                                .sortValue("ACCESS#")
                                .build()))
                        .build())
                .stream()
                .flatMap(page -> page.items().stream())
                .filter(row -> KycFileItemMapper.ACCESS_ENTITY.equals(row.getEntity()))
                .toList();
    }

    @Override
    public void append(DomainEvent event) {
        try {
            table.putItem(PutItemEnhancedRequest.builder(KycFileEntity.class)
                    .item(outbox(event, null))
                    .conditionExpression(expression("attribute_not_exists(PK)"))
                    .build());
        } catch (ConditionalCheckFailedException duplicate) {
            // Event IDs are the idempotency keys for outbox insertions.
        }
    }

    /** D-01 AP6: ACCESS and KycDocumentAccessed outbox rows commit or roll back together. */
    @Override
    public void append(
            com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentAccessAuthorization authorization) {
        var transaction = TransactWriteItemsEnhancedRequest.builder()
                .addPutItem(table, putIf(mapper.accessRecord(authorization.accessRecord()), "attribute_not_exists(PK)"))
                .addPutItem(
                        table,
                        putIf(
                                outbox(
                                        authorization.event(),
                                        authorization.event().auditRecord()),
                                "attribute_not_exists(PK)"))
                .build();
        transact(transaction, ErrorCode.ACCESS_RECORD_FAILED, "Could not atomically record document access");
    }

    private KycFileEntity outbox(DomainEvent event, AuditRecord auditRecord) {
        KycFileEntity row =
                KycFileItemMapper.base("OUTBOX", "OUTBOX#" + event.eventId(), KycFileItemMapper.OUTBOX_ENTITY);
        row.setCloudEvent(CloudEventJson.serialize(event));
        row.setExpiresAt(Instant.now().plusSeconds(OUTBOX_TTL_SECONDS).getEpochSecond());
        if (auditRecord != null) {
            row.setAuditRecord(CloudEventJson.serializeAudit(auditRecord));
        }
        return row;
    }

    private boolean writeTransaction(TransactWriteItemsEnhancedRequest request) {
        enhancedClient.transactWriteItems(request);
        return true;
    }

    private static List<KycFileEntity> collect(SdkIterable<Page<KycFileEntity>> pages) {
        return pages.stream().flatMap(page -> page.items().stream()).toList();
    }

    private void transact(TransactWriteItemsEnhancedRequest request, ErrorCode errorCode, String message) {
        try {
            writeTransaction(request);
        } catch (ConditionalCheckFailedException | TransactionCanceledException exception) {
            throw new DomainException(errorCode, message);
        }
    }

    private static PutItemEnhancedRequest<KycFileEntity> putIf(KycFileEntity row, String condition) {
        return putIf(row, condition, Map.of());
    }

    private static TransactUpdateItemEnhancedRequest<KycFileEntity> updateIf(
            KycFileEntity row, String condition, Map<String, AttributeValue> values) {
        return TransactUpdateItemEnhancedRequest.builder(KycFileEntity.class)
                .item(row)
                .conditionExpression(condition(
                        condition, condition.contains("#status") ? Map.of("#status", "status") : Map.of(), values))
                .build();
    }

    private static PutItemEnhancedRequest<KycFileEntity> putIf(
            KycFileEntity row, String condition, Map<String, AttributeValue> values) {
        return PutItemEnhancedRequest.builder(KycFileEntity.class)
                .item(row)
                .conditionExpression(condition(
                        condition, condition.contains("#status") ? Map.of("#status", "status") : Map.of(), values))
                .build();
    }

    private static Expression condition(
            String expression, Map<String, String> names, Map<String, AttributeValue> values) {
        return Expression.builder()
                .expression(expression)
                .expressionNames(names.isEmpty() ? null : names)
                .expressionValues(values.isEmpty() ? null : values)
                .build();
    }

    private static Expression expression(String expression) {
        return Expression.builder().expression(expression).build();
    }

    private static AttributeValue string(String value) {
        return AttributeValue.builder().s(value).build();
    }

    private static AttributeValue number(long value) {
        return AttributeValue.builder().n(Long.toString(value)).build();
    }
}

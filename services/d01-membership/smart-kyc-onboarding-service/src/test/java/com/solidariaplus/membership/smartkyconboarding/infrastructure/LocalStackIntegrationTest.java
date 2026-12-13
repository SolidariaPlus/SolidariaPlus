package com.solidariaplus.membership.smartkyconboarding.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.SessionRevocation;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.config.AppProperties;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.encryption.FieldEncryptionAdapter;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.persistence.DynamoDbKycFileAdapter;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.security.DynamoDbSessionRevocationAdapter;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.storage.S3DocumentAdapter;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.localstack.LocalStackContainer;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.CreateTableRequest;
import software.amazon.awssdk.services.dynamodb.model.GlobalSecondaryIndex;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.Projection;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Integration suite against LocalStack (DynamoDB, KMS, S3). The table is created from the repository's
 * {@code dynamodb/smart-kyc-onboarding/create-table.json}, so the deployed schema and the adapter are checked together.
 */
@Testcontainers
class LocalStackIntegrationTest {
    private static final String TABLE = "smart-kyc-onboarding";
    private static final String BUCKET = "kyc-documents-it";
    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final UUID MEMBER_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a91");
    private static final String PLAIN_ID = "1710034065";
    private static final String PLAIN_NAME = "ANA PEREZ";

    @Container
    static final LocalStackContainer LOCALSTACK =
            new LocalStackContainer("localstack/localstack:3.8").withServices("dynamodb", "kms", "s3");

    private static DynamoDbClient dynamo;
    private static DynamoDbKycFileAdapter adapter;
    private static FieldEncryptionAdapter kmsEncryption;
    private static S3Client s3;
    private static S3Presigner presigner;

    @BeforeAll
    static void startInfrastructure() throws Exception {
        var credentials = StaticCredentialsProvider.create(
                AwsBasicCredentials.create(LOCALSTACK.getAccessKey(), LOCALSTACK.getSecretKey()));
        Region region = Region.of(LOCALSTACK.getRegion());
        URI endpoint = LOCALSTACK.getEndpoint();
        dynamo = DynamoDbClient.builder()
                .endpointOverride(endpoint)
                .credentialsProvider(credentials)
                .region(region)
                .build();
        createTableFromRepositoryDefinition();

        KmsClient kms = KmsClient.builder()
                .endpointOverride(endpoint)
                .credentialsProvider(credentials)
                .region(region)
                .build();
        String keyId = kms.createKey(b -> b.description("it")).keyMetadata().keyId();
        AppProperties properties = new AppProperties();
        properties.getKms().setKeyId(keyId);
        properties
                .getEncryption()
                .setBlindIndexKey(java.util.Base64.getEncoder().encodeToString(new byte[32]));
        // No "local"/"test" profile: this exercises the real KMS envelope path (generateDataKey/decrypt).
        kmsEncryption = new FieldEncryptionAdapter(kms, properties, new MockEnvironment());
        adapter = new DynamoDbKycFileAdapter(
                DynamoDbEnhancedClient.builder().dynamoDbClient(dynamo).build(), kmsEncryption, kmsEncryption, TABLE);

        s3 = S3Client.builder()
                .endpointOverride(endpoint)
                .credentialsProvider(credentials)
                .region(region)
                .forcePathStyle(true)
                .build();
        s3.createBucket(CreateBucketRequest.builder().bucket(BUCKET).build());
        // Versioning is on in the real bucket (kyc-documents module); uploadedMetadata needs the version id.
        s3.putBucketVersioning(b -> b.bucket(BUCKET)
                .versioningConfiguration(
                        v -> v.status(software.amazon.awssdk.services.s3.model.BucketVersioningStatus.ENABLED)));
        presigner = S3Presigner.builder()
                .endpointOverride(endpoint)
                .credentialsProvider(credentials)
                .region(region)
                .serviceConfiguration(
                        S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
    }

    // ---------------------------------------------------------------- access pattern 1 + rollback

    @Test
    void ap1OpensFileWithFourSlotsAtomicallyAndRejectsDuplicateWithoutPartialWrites() {
        KycFile file = openFile(uuid7(), NOW);

        adapter.saveNewFileWithSlots(file);

        assertThat(partition(file.fileId())).hasSize(5);
        assertThatThrownBy(() -> adapter.saveNewFileWithSlots(file))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.KYC_FILE_ALREADY_OPEN));
        assertThat(partition(file.fileId())).hasSize(5);
    }

    @Test
    void ap1RollsBackEveryItemWhenOneSlotAlreadyExists() {
        KycFile first = openFile(uuid7(), NOW);
        adapter.saveNewFileWithSlots(first);
        // Same file id (so the slot keys collide) but fresh document ids: META collides, so nothing may be written.
        KycFile colliding = openFile(first.fileId(), NOW.plusSeconds(5));

        assertThatThrownBy(() -> adapter.saveNewFileWithSlots(colliding)).isInstanceOf(DomainException.class);

        assertThat(partition(first.fileId())).hasSize(5);
        assertThat(adapter.findById(first.fileId()).orElseThrow().openedAt()).isEqualTo(NOW);
    }

    // ---------------------------------------------------------------- access patterns 2, 3

    @Test
    void ap2ReadsTheAggregateByBaseTablePartition() {
        KycFile file = openFile(uuid7(), NOW);
        adapter.saveNewFileWithSlots(file);

        KycFile loaded = adapter.findById(file.fileId()).orElseThrow();

        assertThat(loaded.fileId()).isEqualTo(file.fileId());
        assertThat(loaded.documents()).hasSize(4);
        assertThat(adapter.findById(uuid7())).isEmpty();
        assertThat(adapter.existsById(file.fileId())).isTrue();
        assertThat(adapter.existsById(uuid7())).isFalse();
    }

    @Test
    void ap3FindsFilesByMemberAndDocumentsThroughGsi1() {
        UUID member = uuid7();
        KycFile file = openFile(uuid7(), member, NOW);
        adapter.saveNewFileWithSlots(file);

        var byMember = adapter.findForSupervision("sup", null, null, member, null, 0, 10);
        KycFile byDocument = adapter.findByDocumentId(
                        file.documents().getFirst().documentId())
                .orElseThrow();

        assertThat(byMember.files()).extracting(KycFile::fileId).containsExactly(file.fileId());
        assertThat(byDocument.fileId()).isEqualTo(file.fileId());
        assertThat(adapter.findByDocumentId(uuid7())).isEmpty();
    }

    // ---------------------------------------------------------------- access pattern 4 (sparse GSI2)

    @Test
    void ap4ReviewQueueIsASparseGsi2OrderedOldestFirst() {
        KycFile older = readyFile(uuid7(), MEMBER_ID, NOW.minusSeconds(3600));
        KycFile newer = readyFile(uuid7(), MEMBER_ID, NOW);
        KycFile open = openFile(uuid7(), NOW); // not ready: must stay out of the sparse index
        adapter.saveNewFileWithSlots(newer);
        adapter.saveNewFileWithSlots(older);
        adapter.saveNewFileWithSlots(open);

        var queue = dynamo.query(QueryRequest.builder()
                .tableName(TABLE)
                .indexName("GSI2")
                .keyConditionExpression("GSI2PK = :p")
                .expressionAttributeValues(Map.of(":p", s("STATUS#READY_FOR_REVIEW")))
                .build());

        List<String> pks = queue.items().stream().map(i -> i.get("PK").s()).toList();
        assertThat(pks).containsSubsequence("FILE#" + older.fileId(), "FILE#" + newer.fileId());
        assertThat(pks).doesNotContain("FILE#" + open.fileId());
        assertThat(adapter.findForSupervision("sup", null, null, null, "READY_FOR_REVIEW", 0, 50)
                        .files())
                .extracting(KycFile::fileId)
                .containsSubsequence(older.fileId(), newer.fileId())
                .doesNotContain(open.fileId());
    }

    // ---------------------------------------------------------------- access pattern 5

    @Test
    void ap5ClaimIsConditionalOnTheDocumentStateAndIdempotentPerJob() {
        KycFile file = openFile(uuid7(), NOW);
        adapter.saveNewFileWithSlots(file);
        Document uploaded =
                file.documents().getFirst().recordUpload("files/x", "v1", "a".repeat(64), NOW.plusSeconds(1));
        KycFile processing = file.replaceDocument(uploaded.beginProcessing(), NOW.plusSeconds(1));
        UUID jobId = uuid7();

        boolean first = adapter.claimUploadedDocument(jobId, processing, file.version());
        boolean redelivery = adapter.claimUploadedDocument(uuid7(), processing, file.version());

        assertThat(first).isTrue();
        assertThat(redelivery).isFalse();
    }

    // ---------------------------------------------------------------- access patterns 6, 8

    @Test
    void ap6And8AccessRecordAndAuditOutboxCommitTogetherAndAreReadByPrefix() {
        KycFile file = openFile(uuid7(), NOW);
        adapter.saveNewFileWithSlots(file);
        DocumentAccessAuthorization authorization = authorization(file.fileId());

        adapter.append(authorization);

        var access = scanByEntity("AccessRecord", file.fileId());
        assertThat(access).hasSize(1);
        assertThat(access.getFirst().get("SK").s()).startsWith("ACCESS#");
        var outbox = outboxFor("KycDocumentAccessed");
        assertThat(outbox).isNotEmpty();
        // Idempotency: the same access cannot be committed twice and leaves no stray outbox row.
        int outboxBefore = outboxFor("KycDocumentAccessed").size();
        assertThatThrownBy(() -> adapter.append(authorization))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_RECORD_FAILED));
        assertThat(outboxFor("KycDocumentAccessed")).hasSize(outboxBefore);
        assertThat(scanByEntity("AccessRecord", file.fileId())).hasSize(1);
    }

    // ---------------------------------------------------------------- access pattern 7

    @Test
    void ap7DecisionUpdatesOpinionAndMetaClearsGsi2AndWritesOutboxWithTtlAndNoPii() throws Exception {
        KycFile ready = readyFile(uuid7(), MEMBER_ID, NOW);
        adapter.saveNewFileWithSlots(ready);
        KycFile certified = ready.decideBond(BondDecision.CERTIFIED, "board-sub", NOW.plusSeconds(60));
        BondCertified event = new BondCertified(uuid7(), MEMBER_ID, ready.fileId(), BondType.NEIGHBOURHOOD, NOW);
        AuditRecord audit = new AuditRecord(
                uuid7(),
                "ACTION",
                "BOND_CERTIFIED",
                "board-sub",
                ActorRole.BOARD,
                "KycFile",
                ready.fileId(),
                "SUCCESS",
                NOW.plusSeconds(60));

        adapter.saveDecisionWithEvents(certified, event, audit, ready.version());

        var meta = dynamo.getItem(b -> b.tableName(TABLE).key(key("FILE#" + ready.fileId(), "META")))
                .item();
        assertThat(meta.get("status").s()).isEqualTo("CERTIFIED");
        assertThat(meta).doesNotContainKeys("GSI2PK", "GSI2SK");
        var opinion = dynamo.getItem(b -> b.tableName(TABLE).key(key("FILE#" + ready.fileId(), "OPINION")))
                .item();
        assertThat(opinion.get("decision").s()).isEqualTo("CERTIFIED");

        var outbox = outboxFor("BondCertified");
        var row = outbox.stream()
                .filter(i -> i.get("cloudEvent").s().contains(ready.fileId().toString()))
                .findFirst()
                .orElseThrow();
        long ttl = Long.parseLong(row.get("expiresAt").n());
        assertThat(ttl - Instant.now().getEpochSecond()).isBetween(7L * 86400 - 120, 7L * 86400 + 120);
        JsonNode cloudEvent = new ObjectMapper().readTree(row.get("cloudEvent").s());
        assertThat(cloudEvent.get("specversion").asText()).isEqualTo("1.0");
        assertThat(cloudEvent.get("type").asText()).contains("BondCertified");
        assertThat(row.get("cloudEvent").s()).doesNotContain(PLAIN_ID, PLAIN_NAME);
        assertThat(row.get("entity").s()).isEqualTo("Outbox");
    }

    @Test
    void ap7SecondDecisionFailsWholeTransactionAndWritesNoSecondEvent() {
        KycFile ready = readyFile(uuid7(), MEMBER_ID, NOW);
        adapter.saveNewFileWithSlots(ready);
        KycFile certified = ready.decideBond(BondDecision.CERTIFIED, "board-sub", NOW.plusSeconds(60));
        BondCertified event = new BondCertified(uuid7(), MEMBER_ID, ready.fileId(), BondType.NEIGHBOURHOOD, NOW);
        AuditRecord audit = new AuditRecord(
                uuid7(),
                "ACTION",
                "BOND_CERTIFIED",
                "board-sub",
                ActorRole.BOARD,
                "KycFile",
                ready.fileId(),
                "SUCCESS",
                NOW);
        adapter.saveDecisionWithEvents(certified, event, audit, ready.version());
        int outboxRows = scanAll("Outbox").size();
        BondCertified second = new BondCertified(uuid7(), MEMBER_ID, ready.fileId(), BondType.NEIGHBOURHOOD, NOW);

        assertThatThrownBy(() -> adapter.saveDecisionWithEvents(certified, second, audit, ready.version()))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.CONCURRENT_MODIFICATION));

        assertThat(scanAll("Outbox")).hasSize(outboxRows);
    }

    // ---------------------------------------------------------------- KMS field encryption (ADR-063)

    @Test
    void personalFieldsArePersistedAsEncryptedBinaryAttributes() {
        KycFile ready = readyFile(uuid7(), MEMBER_ID, NOW);
        adapter.saveNewFileWithSlots(ready);

        var identity = dynamo.getItem(b -> b.tableName(TABLE).key(key("FILE#" + ready.fileId(), "IDENTITY")))
                .item();
        for (String attribute : List.of("namesEnc", "idNumberEnc", "birthDateEnc", "expiryDateEnc")) {
            assertThat(identity.get(attribute).b()).as(attribute).isNotNull();
            assertThat(new String(identity.get(attribute).b().asByteArray(), StandardCharsets.ISO_8859_1))
                    .doesNotContain(PLAIN_ID, PLAIN_NAME);
        }
        assertThat(identity.get("idNumberBlindIndex").s()).isNotEqualTo(PLAIN_ID);
        KycFile loaded = adapter.findById(ready.fileId()).orElseThrow();
        assertThat(loaded.identity().idNumber()).isEqualTo(PLAIN_ID);
        assertThat(loaded.identity().names()).isEqualTo(PLAIN_NAME);
        // 120-day retention metadata (ADR-066).
        assertThat(Instant.parse(identity.get("retentionExpiresAt").s())).isEqualTo(NOW.plus(Duration.ofDays(120)));
    }

    @Test
    void kmsEnvelopeCiphertextIsBoundToItsFile() {
        KycFile a = openFile(uuid7(), NOW);
        KycFile b = openFile(uuid7(), NOW);
        byte[] ciphertext = kmsEncryption.encrypt(a, PLAIN_ID.getBytes(StandardCharsets.UTF_8));

        assertThat(kmsEncryption.decrypt(a, ciphertext)).isEqualTo(PLAIN_ID.getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> kmsEncryption.decrypt(b, ciphertext))
                .isInstanceOf(FieldEncryptionAdapter.FieldEncryptionException.class);
        assertThat(kmsEncryption.blindIndex(PLAIN_ID)).isEqualTo(kmsEncryption.blindIndex(" " + PLAIN_ID + " "));
    }

    // ---------------------------------------------------------------- S3 presigned URLs

    @Test
    void presignedPutAndGetRoundTripUseTheDocumentKeyAndFiveMinuteExpiry() throws Exception {
        AppProperties properties = new AppProperties();
        properties.getStorage().setBucket(BUCKET);
        S3DocumentAdapter storage = new S3DocumentAdapter(s3, presigner, properties);
        UUID fileId = uuid7();
        UUID documentId = uuid7();
        byte[] body = "kyc-bytes".getBytes(StandardCharsets.UTF_8);

        URI put = storage.presignUpload(fileId, documentId, Duration.ofMinutes(30));
        HttpClient http = HttpClient.newHttpClient();
        var putResponse = http.send(
                HttpRequest.newBuilder(put)
                        .PUT(HttpRequest.BodyPublishers.ofByteArray(body))
                        .build(),
                HttpResponse.BodyHandlers.discarding());
        AccessRecord access = new AccessRecord(
                uuid7(), fileId, documentId, "teller", ActorRole.TELLER, AccessChannel.GRAPHQL, null, NOW);
        URI get = storage.presignDownload(
                new DocumentAccessAuthorization(
                        access, new KycDocumentAccessed(uuid7(), audit(fileId, access.accessId()))),
                Duration.ofMinutes(30));
        var getResponse = http.send(HttpRequest.newBuilder(get).GET().build(), HttpResponse.BodyHandlers.ofByteArray());

        assertThat(put.getPath()).endsWith("/files/" + fileId + "/" + documentId);
        assertThat(put.getRawQuery()).contains("X-Amz-Expires=300");
        assertThat(get.getRawQuery()).contains("X-Amz-Expires=300");
        assertThat(putResponse.statusCode()).isEqualTo(200);
        assertThat(getResponse.statusCode()).isEqualTo(200);
        assertThat(getResponse.body()).isEqualTo(body);
    }

    @Test
    void uploadedMetadataReadsVersionAndSha256FromTheStoredObject() {
        AppProperties properties = new AppProperties();
        properties.getStorage().setBucket(BUCKET);
        UUID fileId = uuid7();
        UUID documentId = uuid7();
        String key = S3DocumentAdapter.objectKey(fileId, documentId);
        byte[] content = "kyc-document".getBytes(StandardCharsets.UTF_8);
        s3.putObject(
                PutObjectRequest.builder()
                        .bucket(BUCKET)
                        .key(key)
                        .checksumSHA256(java.util.Base64.getEncoder().encodeToString(sha256(content)))
                        .build(),
                RequestBody.fromBytes(content));

        var metadata = new S3DocumentAdapter(s3, presigner, properties).uploadedMetadata(key);

        assertThat(metadata.sha256()).isEqualTo(java.util.HexFormat.of().formatHex(sha256(content)));
    }

    @Test
    void uploadWithoutClientChecksumIsHashedByTheServiceFromTheStoredObject() {
        AppProperties properties = new AppProperties();
        properties.getStorage().setBucket(BUCKET);
        String key = S3DocumentAdapter.objectKey(uuid7(), uuid7());
        byte[] content = "uploaded-with-a-plain-presigned-put".getBytes(StandardCharsets.UTF_8);
        s3.putObject(PutObjectRequest.builder().bucket(BUCKET).key(key).build(), RequestBody.fromBytes(content));

        var metadata = new S3DocumentAdapter(s3, presigner, properties).uploadedMetadata(key);

        assertThat(metadata.versionId()).isNotBlank();
        assertThat(metadata.sha256()).isEqualTo(java.util.HexFormat.of().formatHex(sha256(content)));
    }

    // ---------------------------------------------------------------- session revocation (RNF-SEG-03)

    @Test
    void sessionRevocationIsVisibleImmediatelyAfterItIsRecorded() {
        var revocations = new DynamoDbSessionRevocationAdapter(
                DynamoDbEnhancedClient.builder().dynamoDbClient(dynamo).build(), TABLE);
        String subject = "user-" + uuid7();
        assertThat(revocations.isRevoked(subject, Instant.now())).isFalse();

        revocations.recordRevocation(new SessionRevocation(
                uuid7(),
                subject,
                null,
                SessionRevocation.Scope.ALL_SESSIONS,
                SessionRevocation.Reason.SIGN_OUT,
                Instant.now(),
                Instant.now().plusSeconds(600)));

        assertThat(revocations.isRevoked(subject, Instant.now())).isTrue();
        assertThat(revocations.isRevoked("someone-else", Instant.now())).isFalse();
    }

    // ---------------------------------------------------------------- helpers

    private static void createTableFromRepositoryDefinition() throws Exception {
        Path definition = Path.of(System.getProperty("contracts.dir"))
                .resolveSibling("dynamodb/smart-kyc-onboarding/create-table.json");
        JsonNode json = new ObjectMapper().readTree(Files.readString(definition));
        List<AttributeDefinition> attributes = new ArrayList<>();
        json.get("AttributeDefinitions")
                .forEach(a -> attributes.add(AttributeDefinition.builder()
                        .attributeName(a.get("AttributeName").asText())
                        .attributeType(a.get("AttributeType").asText())
                        .build()));
        List<GlobalSecondaryIndex> indexes = new ArrayList<>();
        json.get("GlobalSecondaryIndexes")
                .forEach(g -> indexes.add(GlobalSecondaryIndex.builder()
                        .indexName(g.get("IndexName").asText())
                        .keySchema(keySchema(g.get("KeySchema")))
                        .projection(Projection.builder().projectionType("ALL").build())
                        .build()));
        dynamo.createTable(CreateTableRequest.builder()
                .tableName(TABLE)
                .attributeDefinitions(attributes)
                .keySchema(keySchema(json.get("KeySchema")))
                .globalSecondaryIndexes(indexes)
                .billingMode(BillingMode.PAY_PER_REQUEST)
                .build());
    }

    private static List<KeySchemaElement> keySchema(JsonNode node) {
        List<KeySchemaElement> elements = new ArrayList<>();
        node.forEach(k -> elements.add(KeySchemaElement.builder()
                .attributeName(k.get("AttributeName").asText())
                .keyType(k.get("KeyType").asText())
                .build()));
        return elements;
    }

    private static List<Map<String, AttributeValue>> partition(UUID fileId) {
        return dynamo.query(QueryRequest.builder()
                        .tableName(TABLE)
                        .keyConditionExpression("PK = :p")
                        .expressionAttributeValues(Map.of(":p", s("FILE#" + fileId)))
                        .consistentRead(true)
                        .build())
                .items();
    }

    private static List<Map<String, AttributeValue>> scanAll(String entity) {
        return dynamo
                .scanPaginator(ScanRequest.builder()
                        .tableName(TABLE)
                        .filterExpression("entity = :e")
                        .expressionAttributeValues(Map.of(":e", s(entity)))
                        .build())
                .items()
                .stream()
                .toList();
    }

    private static List<Map<String, AttributeValue>> scanByEntity(String entity, UUID fileId) {
        return scanAll(entity).stream()
                .filter(i -> i.get("PK").s().equals("FILE#" + fileId))
                .toList();
    }

    private static List<Map<String, AttributeValue>> outboxFor(String eventType) {
        return scanAll("Outbox").stream()
                .filter(i -> i.containsKey("cloudEvent")
                        && (i.get("cloudEvent").s().contains(eventType)
                                || (i.containsKey("auditRecord") && "KycDocumentAccessed".equals(eventType))))
                .toList();
    }

    /** Time-ordered UUIDv7, the identifier format the domain requires. */
    private static byte[] sha256(byte[] value) {
        try {
            return java.security.MessageDigest.getInstance("SHA-256").digest(value);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static UUID uuid7() {
        java.util.concurrent.ThreadLocalRandom random = java.util.concurrent.ThreadLocalRandom.current();
        long msb = (System.currentTimeMillis() << 16) | 0x7000L | (random.nextLong() & 0x0FFFL);
        long lsb = (random.nextLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
        return new UUID(msb, lsb);
    }

    private static Map<String, AttributeValue> key(String pk, String sk) {
        return Map.of("PK", s(pk), "SK", s(sk));
    }

    private static AttributeValue s(String value) {
        return AttributeValue.builder().s(value).build();
    }

    private static AuditRecord audit(UUID fileId, UUID accessId) {
        return new AuditRecord(
                accessId,
                "ACCESS",
                "KYC_DOCUMENT_ACCESSED",
                "teller",
                ActorRole.TELLER,
                "KycFile",
                fileId,
                "SUCCESS",
                NOW);
    }

    private static DocumentAccessAuthorization authorization(UUID fileId) {
        UUID accessId = uuid7();
        AccessRecord access = new AccessRecord(
                accessId, fileId, uuid7(), "teller", ActorRole.TELLER, AccessChannel.GRAPHQL, null, NOW);
        return new DocumentAccessAuthorization(access, new KycDocumentAccessed(uuid7(), audit(fileId, accessId)));
    }

    private static KycFile openFile(UUID fileId, Instant openedAt) {
        return openFile(fileId, MEMBER_ID, openedAt);
    }

    private static KycFile openFile(UUID fileId, UUID memberId, Instant openedAt) {
        List<DocumentSlot> slots = new ArrayList<>();
        for (DocumentType type : DocumentType.values()) {
            slots.add(new DocumentSlot(type, Document.awaitingUpload(uuid7(), type)));
        }
        return KycFile.open(fileId, memberId, "teller-sub", openedAt, ExtractionMode.MANUAL, slots);
    }

    private static KycFile readyFile(UUID fileId, UUID memberId, Instant openedAt) {
        ExtractedFields fields = new ExtractedFields(
                PLAIN_NAME, PLAIN_ID, Instant.parse("1990-01-02T00:00:00Z"), Instant.parse("2030-01-02T00:00:00Z"));
        Document processed = new Document(
                uuid7(),
                DocumentType.IDENTITY_CARD_FRONT,
                DocumentStatus.PROCESSED,
                "files/" + fileId + "/document",
                "version-1",
                "a".repeat(64),
                openedAt.plusSeconds(300),
                fields,
                Set.of(),
                null,
                Set.of(),
                1,
                openedAt);
        return new KycFile(
                fileId,
                memberId,
                KycFileStatus.READY_FOR_REVIEW,
                ExtractionMode.AI_ASSISTED,
                "teller-sub",
                openedAt,
                openedAt,
                3,
                List.of(new DocumentSlot(DocumentType.IDENTITY_CARD_FRONT, processed)),
                ConfirmedIdentity.confirm(fields, "teller-sub", openedAt),
                BondOpinion.proposed(
                        new BondProposal(BondType.NEIGHBOURHOOD, BondDecision.CERTIFIED), "1.0", List.of(), openedAt));
    }
}

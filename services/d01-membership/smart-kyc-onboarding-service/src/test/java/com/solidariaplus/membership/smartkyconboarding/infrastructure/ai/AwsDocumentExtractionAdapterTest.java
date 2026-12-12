package com.solidariaplus.membership.smartkyconboarding.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondEvidenceOutcome;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Document;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentSlot;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractedFields;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepositoryPort;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.config.AppProperties;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.bedrockruntime.model.ContentBlock;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseOutput;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseRequest;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseResponse;
import software.amazon.awssdk.services.bedrockruntime.model.Message;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

/** Fault injection for the AI chain (RES-17, RF-02-06): outages must surface as typed errors, never fake data. */
class AwsDocumentExtractionAdapterTest {
    private static final UUID FILE_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90");
    private static final UUID MEMBER_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a91");
    private static final UUID DOCUMENT_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a92");
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0, 0, 0, 0};
    private static final byte[] JPEG = {(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0};
    private static final byte[] PDF = "%PDF-1.7".getBytes(StandardCharsets.UTF_8);
    private static final String ID_TEXT =
            "names: ANA PEREZ\nidNumber: 1710034065\nbirthDate: 1990-01-02\nexpiryDate: 2030-01-02\n";

    private final S3Client s3 = mock(S3Client.class);
    private final BedrockRuntimeClient bedrock = mock(BedrockRuntimeClient.class);
    private final TextractAdapter textract = mock(TextractAdapter.class);
    private final RekognitionAdapter rekognition = mock(RekognitionAdapter.class);
    private final KycFileRepositoryPort repository = mock(KycFileRepositoryPort.class);
    private AiResilience resilience;
    private AwsDocumentExtractionAdapter adapter;
    private byte[] storedObject = PNG;

    @BeforeEach
    void setUp() {
        resilience = new AiResilience(Duration.ofSeconds(5));
        AppProperties properties = new AppProperties();
        properties.getStorage().setBucket("kyc-documents");
        when(s3.getObjectAsBytes(any(GetObjectRequest.class)))
                .thenAnswer(call ->
                        ResponseBytes.fromByteArray(GetObjectResponse.builder().build(), storedObject));
        adapter = new AwsDocumentExtractionAdapter(
                s3,
                properties,
                repository,
                textract,
                new BedrockNovaAdapter(bedrock, resilience, properties),
                rekognition,
                resilience);
    }

    @AfterEach
    void tearDown() {
        resilience.shutdown();
    }

    @Test
    void textractTextIsParsedIntoIdentityFields() {
        when(textract.analyzeDocument(any())).thenReturn(ID_TEXT.getBytes(StandardCharsets.UTF_8));

        ExtractedFields fields = adapter.extractWithTextract(DOCUMENT_ID, "files/a/b");

        assertThat(fields.names()).isEqualTo("ANA PEREZ");
        assertThat(fields.idNumber()).isEqualTo("1710034065");
        assertThat(fields.birthDate()).isEqualTo(Instant.parse("1990-01-02T00:00:00Z"));
        assertThat(fields.expiryDate()).isEqualTo(Instant.parse("2030-01-02T00:00:00Z"));
    }

    @Test
    void textractTextFallsBackToPrintedDatesAndBareIdNumber() {
        when(textract.analyzeDocument(any()))
                .thenReturn(
                        "nombres: ANA PEREZ\n1710034065\n02/01/1990\n02-01-2030\n".getBytes(StandardCharsets.UTF_8));

        ExtractedFields fields = adapter.extractWithTextract(DOCUMENT_ID, "files/a/b");

        assertThat(fields.idNumber()).isEqualTo("1710034065");
        assertThat(fields.birthDate()).isEqualTo(Instant.parse("1990-01-02T00:00:00Z"));
        assertThat(fields.expiryDate()).isEqualTo(Instant.parse("2030-01-02T00:00:00Z"));
    }

    @Test
    void unreadableTextIsRejectedInsteadOfInventingFields() {
        when(textract.analyzeDocument(any())).thenReturn("blurry nothing".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> adapter.extractWithTextract(DOCUMENT_ID, "files/a/b"))
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.EXTRACTION_INVALID));
    }

    @Test
    void novaLiteJsonIsParsedForPngJpegAndPdf() {
        respondWithText("{\"names\":\"ANA PEREZ\",\"idNumber\":\"1710034065\","
                + "\"birthDate\":\"1990-01-02\",\"expiryDate\":\"2030-01-02\"}");
        ExtractedFields first = new ExtractedFields(
                "A", "1710034065", Instant.parse("1990-01-02T00:00:00Z"), Instant.parse("2030-01-02T00:00:00Z"));

        for (byte[] document : List.of(PNG, JPEG, PDF)) {
            storedObject = document;
            assertThat(adapter.extractWithNovaLite(DOCUMENT_ID, "files/a/b", first)
                            .idNumber())
                    .isEqualTo("1710034065");
        }
    }

    @Test
    void novaLiteRejectsUnsupportedFormatsAndEmptyInput() {
        storedObject = new byte[] {1, 2, 3, 4};
        ExtractedFields first = new ExtractedFields(
                "A", "1710034065", Instant.parse("1990-01-02T00:00:00Z"), Instant.parse("2030-01-02T00:00:00Z"));

        assertThatThrownBy(() -> adapter.extractWithNovaLite(DOCUMENT_ID, "files/a/b", first))
                .isInstanceOf(AiTransientException.class);
        assertThatThrownBy(() -> adapter.extractWithNovaLite(DOCUMENT_ID, " ", first))
                .isInstanceOf(IllegalArgumentException.class);
        BedrockNovaAdapter nova = new BedrockNovaAdapter(bedrock, resilience, new AppProperties());
        assertThatThrownBy(() -> nova.extractFields("", PNG)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> nova.extractFields("prompt", new byte[0]))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void bedrockOutageIsATypedTransientErrorAndOpensTheCircuitWithoutFakeSuccess() {
        when(bedrock.converse(any(ConverseRequest.class))).thenThrow(new IllegalStateException("bedrock down"));
        ExtractedFields first = new ExtractedFields(
                "A", "1710034065", Instant.parse("1990-01-02T00:00:00Z"), Instant.parse("2030-01-02T00:00:00Z"));

        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> adapter.extractWithNovaLite(DOCUMENT_ID, "files/a/b", first))
                    .isInstanceOf(AiTransientException.class);
        }

        assertThat(adapter.isNovaLiteAvailable()).isFalse();
        // Rekognition has its own circuit: a Bedrock outage must not disable the face comparison.
        assertThat(adapter.isRekognitionAvailable()).isTrue();
        assertThatThrownBy(() -> adapter.assessBondEvidence(DOCUMENT_ID, "files/a/b"))
                .isInstanceOf(AiTransientException.class);
    }

    @Test
    void emptyBedrockAnswerIsNotTreatedAsSuccess() {
        respondWithText("   ");

        assertThatThrownBy(() -> adapter.assessBondEvidence(DOCUMENT_ID, "files/a/b"))
                .isInstanceOf(AiTransientException.class);
        assertThat(adapter.isNovaLiteAvailable()).isTrue();
    }

    @Test
    void bondEvidenceAssessmentParsesKnownEnumsAndRejectsUnknownOnes() {
        respondWithText("{\"bondType\":\"NEIGHBOURHOOD\",\"outcome\":\"VERIFIED\"}");
        var assessment = adapter.assessBondEvidence(DOCUMENT_ID, "files/a/b");
        assertThat(assessment.bondType()).isEqualTo(BondType.NEIGHBOURHOOD);
        assertThat(assessment.outcome()).isEqualTo(BondEvidenceOutcome.VERIFIED);

        respondWithText("{\"bondType\":\"MADE_UP\",\"outcome\":\"VERIFIED\"}");
        assertThatThrownBy(() -> adapter.assessBondEvidence(DOCUMENT_ID, "files/a/b"))
                .isInstanceOf(AiTransientException.class);
        respondWithText("no json at all");
        assertThatThrownBy(() -> adapter.assessBondEvidence(DOCUMENT_ID, "files/a/b"))
                .isInstanceOf(AiTransientException.class);
    }

    @Test
    void faceComparisonUsesTheIdentityFrontAndFailsClosedWhenItIsMissing() {
        KycFile file = fileWithIdentityFront("files/" + FILE_ID + "/front");
        when(repository.findById(FILE_ID)).thenReturn(Optional.of(file));
        when(rekognition.compareFaces(any(), any())).thenReturn(97.5);

        assertThat(adapter.compareFaces(FILE_ID, DOCUMENT_ID, "files/a/portrait"))
                .isEqualTo(97.5);

        when(repository.findById(FILE_ID)).thenReturn(Optional.of(fileWithIdentityFront(null)));
        assertThatThrownBy(() -> adapter.compareFaces(FILE_ID, DOCUMENT_ID, "files/a/portrait"))
                .isInstanceOf(AiTransientException.class);
        when(repository.findById(FILE_ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> adapter.compareFaces(FILE_ID, DOCUMENT_ID, "files/a/portrait"))
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    void storageFailuresAreTransientToo() {
        when(s3.getObjectAsBytes(any(GetObjectRequest.class))).thenThrow(new IllegalStateException("s3 down"));

        assertThatThrownBy(() -> adapter.extractWithTextract(DOCUMENT_ID, "files/a/b"))
                .isInstanceOf(AiTransientException.class);
    }

    private void respondWithText(String text) {
        when(bedrock.converse(any(ConverseRequest.class)))
                .thenReturn(ConverseResponse.builder()
                        .output(ConverseOutput.builder()
                                .message(Message.builder()
                                        .content(ContentBlock.builder()
                                                .text(text)
                                                .build())
                                        .build())
                                .build())
                        .build());
    }

    private static KycFile fileWithIdentityFront(String s3Key) {
        List<DocumentSlot> slots = new ArrayList<>();
        int suffix = 3;
        for (DocumentType type : DocumentType.values()) {
            UUID id = UUID.fromString(String.format("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b%04d", suffix++));
            Document document = Document.awaitingUpload(id, type);
            if (type == DocumentType.IDENTITY_CARD_FRONT && s3Key != null) {
                document = document.recordUpload(s3Key, "v1", "a".repeat(64), Instant.parse("2026-12-01T10:01:00Z"));
            }
            slots.add(new DocumentSlot(type, document));
        }
        return KycFile.open(
                FILE_ID, MEMBER_ID, "teller", Instant.parse("2026-12-01T10:00:00Z"), ExtractionMode.AI_ASSISTED, slots);
    }
}

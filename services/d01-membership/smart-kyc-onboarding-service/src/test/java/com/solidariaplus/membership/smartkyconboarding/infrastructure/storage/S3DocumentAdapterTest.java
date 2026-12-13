package com.solidariaplus.membership.smartkyconboarding.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.solidariaplus.membership.smartkyconboarding.domain.model.AccessChannel;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ActorRole;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Document;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentAccessAuthorization;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentSlot;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentStatus;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.DocumentStoragePresignPort;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.config.AppProperties;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class S3DocumentAdapterTest {
    private static final UUID FILE_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90");
    private static final UUID MEMBER_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a91");
    private static final UUID DOCUMENT_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a92");
    private static final UUID EVENT_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a93");
    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    @Test
    void presignedPutAndGetUseFiveMinutesAndD01ObjectKeys() {
        S3Client s3 = mock(S3Client.class);
        AppProperties properties = new AppProperties();
        properties.getStorage().setBucket("kyc-documents");
        try (S3Presigner presigner = presigner()) {
            S3DocumentAdapter adapter = new S3DocumentAdapter(s3, presigner, properties);
            URI upload = adapter.presignUpload(FILE_ID, DOCUMENT_ID, Duration.ofMinutes(10));
            URI download = adapter.presignDownload(authorization(), Duration.ofMinutes(5));

            assertThat(upload.toString()).contains("files/" + FILE_ID + "/" + DOCUMENT_ID);
            assertThat(download.toString()).contains("files/" + FILE_ID + "/" + DOCUMENT_ID);
            assertThat(upload.getRawQuery()).contains("X-Amz-Expires=300");
            assertThat(download.getRawQuery()).contains("X-Amz-Expires=300");
        }
    }

    @Test
    void metadataUsesS3VersionAndSha256Checksum() {
        S3Client s3 = mock(S3Client.class);
        byte[] checksum = new byte[32];
        java.util.Arrays.fill(checksum, (byte) 0x5a);
        when(s3.headObject(any(software.amazon.awssdk.services.s3.model.HeadObjectRequest.class)))
                .thenReturn(HeadObjectResponse.builder()
                        .versionId("version-7")
                        .checksumSHA256(Base64.getEncoder().encodeToString(checksum))
                        .build());
        AppProperties properties = new AppProperties();
        try (S3Presigner presigner = presigner()) {
            DocumentStoragePresignPort.UploadedDocumentMetadata metadata = new S3DocumentAdapter(
                            s3, presigner, properties)
                    .uploadedMetadata("files/" + FILE_ID + "/" + DOCUMENT_ID);

            assertThat(metadata.versionId()).isEqualTo("version-7");
            assertThat(metadata.sha256()).isEqualTo("5a".repeat(32));
        }
    }

    private static S3Presigner presigner() {
        return S3Presigner.builder()
                .region(Region.US_WEST_2)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
                .endpointOverride(URI.create("http://localhost:4566"))
                .serviceConfiguration(software.amazon.awssdk.services.s3.S3Configuration.builder()
                        .pathStyleAccessEnabled(true)
                        .build())
                .build();
    }

    private static DocumentAccessAuthorization authorization() {
        Document processed = new Document(
                DOCUMENT_ID,
                DocumentType.IDENTITY_CARD_FRONT,
                DocumentStatus.PROCESSED,
                "files/" + FILE_ID + "/" + DOCUMENT_ID,
                "version-1",
                "a".repeat(64),
                NOW.plusSeconds(300),
                new com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractedFields(
                        "ANA PÉREZ", "1710034065", NOW.minusSeconds(100), NOW.plusSeconds(1000)),
                Set.of(),
                null,
                Set.of(),
                1,
                NOW);
        KycFile file = KycFile.open(
                FILE_ID,
                MEMBER_ID,
                "opaque-teller",
                NOW,
                ExtractionMode.MANUAL,
                List.of(new DocumentSlot(DocumentType.IDENTITY_CARD_FRONT, processed)));
        return DocumentAccessAuthorization.authorize(
                file,
                DOCUMENT_ID,
                "opaque-teller",
                ActorRole.TELLER,
                AccessChannel.GRAPHQL,
                null,
                NOW,
                EVENT_ID,
                UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a94"));
    }
}

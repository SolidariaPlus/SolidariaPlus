package com.solidariaplus.membership.smartkyconboarding.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.solidariaplus.membership.smartkyconboarding.domain.model.BondDecision;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondOpinion;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondProposal;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ConfirmedIdentity;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Document;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentMismatch;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentSlot;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentStatus;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractedFields;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFileStatus;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.config.AppProperties;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.encryption.FieldEncryptionAdapter;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import software.amazon.awssdk.services.kms.KmsClient;

class KycFileItemMapperTest {
    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final UUID FILE_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90");
    private static final UUID MEMBER_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a91");
    private static final UUID DOCUMENT_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a92");
    private static final String PLAIN_ID_NUMBER = "1710034065";
    private final FieldEncryptionAdapter encryptionAdapter = encryptionAdapter();
    private final KycFileItemMapper mapper = new KycFileItemMapper(encryptionAdapter, encryptionAdapter);

    /** Ciphertext as text, so substring checks look for the whole plaintext and not single bytes. */
    private static String asText(byte[] value) {
        return new String(value, StandardCharsets.ISO_8859_1);
    }

    @Test
    void mapsD01FileDocumentIdentityOpinionAndSparseReadyIndexes() {
        KycFile file = readyFile();

        List<KycFileEntity> items = mapper.fileItems(file);
        KycFileEntity meta = entity(items, "KycFile");
        KycFileEntity document = entity(items, "Document");
        KycFileEntity identity = entity(items, "ConfirmedIdentity");
        KycFileEntity opinion = entity(items, "BondOpinion");

        assertThat(meta.getPk()).isEqualTo("FILE#" + FILE_ID);
        assertThat(meta.getSk()).isEqualTo("META");
        assertThat(meta.getGsi1pk()).isEqualTo("MEMBER#" + MEMBER_ID);
        assertThat(meta.getGsi1sk()).isEqualTo("FILE#" + NOW);
        assertThat(meta.getGsi2pk()).isEqualTo("STATUS#READY_FOR_REVIEW");
        assertThat(meta.getGsi2sk()).isEqualTo(file.updatedAt().toString());
        assertThat(document.getPk()).isEqualTo("FILE#" + FILE_ID);
        assertThat(document.getSk()).isEqualTo("DOC#" + DOCUMENT_ID);
        assertThat(document.getGsi1pk()).isEqualTo("DOCUMENT#" + DOCUMENT_ID);
        assertThat(asText(document.getExtractedEnc())).doesNotContain(PLAIN_ID_NUMBER);
        assertThat(identity.getSk()).isEqualTo("IDENTITY");
        assertThat(asText(identity.getNamesEnc())).doesNotContain("ANA PÉREZ");
        assertThat(asText(identity.getIdNumberEnc())).doesNotContain(PLAIN_ID_NUMBER);
        assertThat(identity.getIdNumberBlindIndex()).isNotEqualTo(PLAIN_ID_NUMBER);
        assertThat(Instant.parse(identity.getRetentionExpiresAt())).isEqualTo(NOW.plusSeconds(120L * 86400));
        assertThat(opinion.getSk()).isEqualTo("OPINION");

        assertThat(mapper.toDomain(items)).isEqualTo(file);
        assertThat(meta.getPk()).isEqualTo("FILE#" + FILE_ID);
    }

    @Test
    void certifiedDecisionClearsSparseGsi2Keys() {
        KycFile certified = readyFile().decideBond(BondDecision.CERTIFIED, "board-sub", NOW.plusSeconds(60));

        KycFileEntity meta = mapper.fileMeta(certified);

        assertThat(meta.getStatus()).isEqualTo(KycFileStatus.CERTIFIED.name());
        assertThat(meta.getGsi2pk()).isNull();
        assertThat(meta.getGsi2sk()).isNull();
        assertThat(mapper.opinion(certified, certified.bondOpinion()).getDecision())
                .isEqualTo("CERTIFIED");
    }

    @Test
    void mapsAccessHistoryAndSevenDayPiiFreeOutboxKeys() {
        var access = new com.solidariaplus.membership.smartkyconboarding.domain.model.AccessRecord(
                DOCUMENT_ID,
                FILE_ID,
                DOCUMENT_ID,
                "opaque-reader",
                com.solidariaplus.membership.smartkyconboarding.domain.model.ActorRole.TELLER,
                com.solidariaplus.membership.smartkyconboarding.domain.model.AccessChannel.GRAPHQL,
                null,
                NOW);
        KycFileEntity accessItem = mapper.accessRecord(access);
        var event = new com.solidariaplus.membership.smartkyconboarding.domain.event.KycFileReady(
                UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a93"),
                FILE_ID,
                MEMBER_ID,
                ExtractionMode.MANUAL,
                NOW,
                com.solidariaplus.membership.smartkyconboarding.domain.model.Audience.TELLER);
        KycFileEntity outbox = KycFileItemMapper.base("OUTBOX", "OUTBOX#" + event.eventId(), "Outbox");
        outbox.setCloudEvent(CloudEventJson.serialize(event));
        outbox.setExpiresAt(
                NOW.plusSeconds(DynamoDbKycFileAdapter.OUTBOX_TTL_SECONDS).getEpochSecond());

        assertThat(accessItem.getPk()).isEqualTo("FILE#" + FILE_ID);
        assertThat(accessItem.getSk()).startsWith("ACCESS#" + NOW + "#");
        assertThat(accessItem.getEntity()).isEqualTo("AccessRecord");
        assertThat(outbox.getPk()).isEqualTo("OUTBOX");
        assertThat(outbox.getSk()).isEqualTo("OUTBOX#" + event.eventId());
        assertThat(outbox.getExpiresAt()).isEqualTo(NOW.plusSeconds(7L * 86400).getEpochSecond());
        assertThat(outbox.getCloudEvent())
                .contains("\"specversion\":\"1.0\"", "\"type\":\"ec.solidariaplus.membership.KycFileReady.v1\"");
        assertThat(outbox.getCloudEvent()).doesNotContain(PLAIN_ID_NUMBER, "ANA PÉREZ");
    }

    private static KycFileEntity entity(List<KycFileEntity> rows, String entity) {
        return rows.stream()
                .filter(row -> entity.equals(row.getEntity()))
                .findFirst()
                .orElseThrow();
    }

    private static KycFile readyFile() {
        ExtractedFields fields = new ExtractedFields(
                "ANA PÉREZ",
                PLAIN_ID_NUMBER,
                Instant.parse("1990-01-02T00:00:00Z"),
                Instant.parse("2030-01-02T00:00:00Z"));
        Document processed = new Document(
                DOCUMENT_ID,
                DocumentType.IDENTITY_CARD_FRONT,
                DocumentStatus.PROCESSED,
                "files/" + FILE_ID + "/" + DOCUMENT_ID,
                "version-1",
                "a".repeat(64),
                NOW.plusSeconds(300),
                fields,
                Set.of(DocumentMismatch.NAME),
                0.9,
                Set.of("opaque-reader"),
                1,
                NOW);
        return new KycFile(
                FILE_ID,
                MEMBER_ID,
                KycFileStatus.READY_FOR_REVIEW,
                ExtractionMode.AI_ASSISTED,
                "opaque-opener",
                NOW,
                NOW,
                2,
                List.of(new DocumentSlot(DocumentType.IDENTITY_CARD_FRONT, processed)),
                ConfirmedIdentity.confirm(fields, "board-sub", NOW),
                BondOpinion.proposed(
                        new BondProposal(BondType.NEIGHBOURHOOD, BondDecision.CERTIFIED), "1.0", List.of(), NOW));
    }

    private static FieldEncryptionAdapter encryptionAdapter() {
        AppProperties properties = new AppProperties();
        String key = Base64.getEncoder().encodeToString(new byte[32]);
        properties.getEncryption().setKey(key);
        properties.getEncryption().setBlindIndexKey(key);
        properties.getKms().setKeyId("local-test-key");
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("test");
        return new FieldEncryptionAdapter(mock(KmsClient.class), properties, environment);
    }
}

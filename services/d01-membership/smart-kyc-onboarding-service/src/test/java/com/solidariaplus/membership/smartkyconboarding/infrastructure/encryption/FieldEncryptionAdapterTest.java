package com.solidariaplus.membership.smartkyconboarding.infrastructure.encryption;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.solidariaplus.membership.smartkyconboarding.domain.model.Document;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentSlot;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.kms.KmsClient;

class FieldEncryptionAdapterTest {
    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final KycFile FILE = KycFile.open(
            UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90"),
            UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a91"),
            "opaque-subject",
            NOW,
            ExtractionMode.MANUAL,
            List.of(new DocumentSlot(
                    DocumentType.IDENTITY_CARD_FRONT,
                    Document.awaitingUpload(
                            UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a92"),
                            DocumentType.IDENTITY_CARD_FRONT))));

    @Test
    void localAesKeyringEncryptsAndAuthenticatesFieldsWithoutPersistingPlaintext() {
        FieldEncryptionAdapter adapter = adapter();
        byte[] plaintext = "1710034065".getBytes(StandardCharsets.UTF_8);

        byte[] ciphertext = adapter.encrypt(FILE, plaintext);

        // Whole-plaintext check: AssertJ doesNotContain(byte...) would compare single bytes and be flaky.
        assertThat(new String(ciphertext, StandardCharsets.ISO_8859_1))
                .doesNotContain(new String(plaintext, StandardCharsets.ISO_8859_1));
        assertThat(adapter.decrypt(FILE, ciphertext)).isEqualTo(plaintext);
        assertThat(adapter.encrypt(FILE, plaintext)).isNotEqualTo(ciphertext);
        ciphertext[ciphertext.length - 1] ^= 1;
        assertThatThrownBy(() -> adapter.decrypt(FILE, ciphertext))
                .isInstanceOf(FieldEncryptionAdapter.FieldEncryptionException.class);
    }

    @Test
    void blindIndexIsStableAndRetentionMetadataIs120Days() {
        FieldEncryptionAdapter adapter = adapter();

        assertThat(adapter.blindIndex("1710034065")).isEqualTo(adapter.blindIndex(" 1710034065 "));
        assertThat(adapter.blindIndex("1710034065")).isNotEqualTo(adapter.blindIndex("1710034066"));
        assertThat(FieldEncryptionAdapter.retentionExpiresAt(NOW)).isEqualTo(NOW.plusSeconds(120L * 24 * 60 * 60));
    }

    private static FieldEncryptionAdapter adapter() {
        String key = Base64.getEncoder().encodeToString(new byte[32]);
        return new FieldEncryptionAdapter(mock(KmsClient.class), "local-test-kms-key", key, key, true);
    }
}

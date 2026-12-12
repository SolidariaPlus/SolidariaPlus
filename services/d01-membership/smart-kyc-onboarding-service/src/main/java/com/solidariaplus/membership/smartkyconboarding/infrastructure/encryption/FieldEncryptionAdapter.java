package com.solidariaplus.membership.smartkyconboarding.infrastructure.encryption;

import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.EncryptionService;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.config.AppProperties;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.kms.model.DecryptRequest;
import software.amazon.awssdk.services.kms.model.GenerateDataKeyRequest;

@Component
public class FieldEncryptionAdapter implements EncryptionService {
    private static final byte[] MAGIC = {'K', 'Y', 'C', 1};
    private static final int NONCE_LENGTH = 12;
    private static final Duration PII_RETENTION = Duration.ofDays(120);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final KmsClient kms;
    private final String kmsKeyId;
    private final byte[] localKey;
    private final byte[] blindIndexKey;
    private final boolean localKeyring;

    @Autowired
    public FieldEncryptionAdapter(KmsClient kms, AppProperties properties, Environment environment) {
        this(
                kms,
                properties.getKms().getKeyId(),
                properties.getEncryption().getKey(),
                properties.getEncryption().getBlindIndexKey(),
                environment.acceptsProfiles("local", "test"));
    }

    FieldEncryptionAdapter(
            KmsClient kms, String kmsKeyId, String localKey, String blindIndexKey, boolean localKeyring) {
        this.kms = kms;
        this.kmsKeyId = kmsKeyId;
        this.localKey = decodeKey(localKey, "local encryption key");
        this.blindIndexKey = decodeKey(blindIndexKey, "blind index key");
        this.localKeyring = localKeyring;
    }

    @Override
    public byte[] encrypt(KycFile kycFile, byte[] plaintext) {
        if (kycFile == null || plaintext == null) {
            throw new IllegalArgumentException("KYC file and plaintext are required");
        }
        try {
            byte[] dataKey;
            byte[] encryptedDataKey;
            if (localKeyring) {
                requireKey(localKey, "local encryption key");
                dataKey = localKey.clone();
                encryptedDataKey = new byte[0];
            } else {
                if (kmsKeyId == null || kmsKeyId.isBlank()) {
                    throw new IllegalStateException("KMS key ID must be configured outside local/test profiles");
                }
                var response = kms.generateDataKey(GenerateDataKeyRequest.builder()
                        .keyId(kmsKeyId)
                        .keySpec("AES_256")
                        .encryptionContext(context(kycFile))
                        .build());
                dataKey = response.plaintext().asByteArray();
                encryptedDataKey = response.ciphertextBlob().asByteArray();
            }
            byte[] nonce = new byte[NONCE_LENGTH];
            RANDOM.nextBytes(nonce);
            byte[] encrypted = crypt(Cipher.ENCRYPT_MODE, dataKey, nonce, contextBytes(kycFile), plaintext);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(bytes)) {
                output.write(MAGIC);
                output.writeBoolean(localKeyring);
                output.writeLong(Instant.now().plus(PII_RETENTION).getEpochSecond());
                output.writeInt(encryptedDataKey.length);
                output.write(encryptedDataKey);
                output.write(nonce);
                output.writeInt(encrypted.length);
                output.write(encrypted);
            }
            return bytes.toByteArray();
        } catch (Exception exception) {
            throw new FieldEncryptionException("Could not encrypt KYC attributes", exception);
        }
    }

    @Override
    public byte[] decrypt(KycFile kycFile, byte[] ciphertext) {
        if (kycFile == null || ciphertext == null) {
            throw new IllegalArgumentException("KYC file and ciphertext are required");
        }
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(ciphertext))) {
            byte[] magic = input.readNBytes(MAGIC.length);
            if (!MessageDigest.isEqual(MAGIC, magic)) {
                throw new IllegalArgumentException("Unknown encrypted attribute format");
            }
            boolean localPayload = input.readBoolean();
            input.readLong();
            int wrappedKeyLength = input.readInt();
            if (wrappedKeyLength < 0 || wrappedKeyLength > ciphertext.length) {
                throw new IllegalArgumentException("Invalid encrypted data key length");
            }
            byte[] wrappedKey = input.readNBytes(wrappedKeyLength);
            byte[] nonce = input.readNBytes(NONCE_LENGTH);
            int encryptedLength = input.readInt();
            if (encryptedLength < 0 || encryptedLength > ciphertext.length) {
                throw new IllegalArgumentException("Invalid encrypted attribute length");
            }
            byte[] encrypted = input.readNBytes(encryptedLength);
            if (encrypted.length != encryptedLength || input.available() != 0) {
                throw new IllegalArgumentException("Truncated or trailing encrypted attribute data");
            }
            if (localPayload != localKeyring) {
                throw new IllegalStateException("Encrypted attribute belongs to a different keyring");
            }
            if (localPayload) {
                requireKey(localKey, "local encryption key");
            }
            byte[] dataKey = localPayload
                    ? localKey.clone()
                    : kms.decrypt(DecryptRequest.builder()
                                    .ciphertextBlob(SdkBytes.fromByteArray(wrappedKey))
                                    .encryptionContext(context(kycFile))
                                    .build())
                            .plaintext()
                            .asByteArray();
            return crypt(Cipher.DECRYPT_MODE, dataKey, nonce, contextBytes(kycFile), encrypted);
        } catch (Exception exception) {
            throw new FieldEncryptionException("Could not decrypt KYC attributes", exception);
        }
    }

    /** HMAC-SHA256 lookup token; the identifier itself is never returned or stored by this method. */
    public String blindIndex(String identityNumber) {
        if (identityNumber == null || identityNumber.isBlank()) {
            throw new IllegalArgumentException("Identity number is required");
        }
        requireKey(blindIndexKey, "blind index key");
        try {
            Mac hmac = Mac.getInstance("HmacSHA256");
            hmac.init(new SecretKeySpec(blindIndexKey, "HmacSHA256"));
            byte[] normalized =
                    identityNumber.replaceAll("\\s", "").toUpperCase().getBytes(StandardCharsets.UTF_8);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hmac.doFinal(normalized));
        } catch (GeneralSecurityException exception) {
            throw new FieldEncryptionException("Could not create identity blind index", exception);
        }
    }

    public static Instant retentionExpiresAt(Instant at) {
        return at.plus(PII_RETENTION);
    }

    private static byte[] crypt(int mode, byte[] key, byte[] nonce, byte[] aad, byte[] input)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        cipher.updateAAD(aad);
        return cipher.doFinal(input);
    }

    private static byte[] decodeKey(String value, String name) {
        if (value == null || value.isBlank()) {
            return new byte[0];
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(value);
        } catch (IllegalArgumentException notBase64) {
            decoded = value.getBytes(StandardCharsets.UTF_8);
        }
        if (decoded.length < 32) {
            throw new IllegalArgumentException(name + " must contain at least 256 bits");
        }
        return decoded.length == 32 ? decoded : java.util.Arrays.copyOf(decoded, 32);
    }

    private static void requireKey(byte[] key, String name) {
        if (key.length != 32) {
            throw new IllegalStateException(name + " must be configured as a 256-bit key");
        }
    }

    private static java.util.Map<String, String> context(KycFile file) {
        return java.util.Map.of(
                "purpose", "smart-kyc-pii", "fileId", file.fileId().toString());
    }

    private static byte[] contextBytes(KycFile file) {
        return (file.fileId() + ":smart-kyc-pii").getBytes(StandardCharsets.UTF_8);
    }

    public static final class FieldEncryptionException extends RuntimeException {
        public FieldEncryptionException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

package com.solidariaplus.membership.smartkyconboarding.infrastructure.storage;

import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentAccessAuthorization;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.DocumentStoragePresignPort;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.config.AppProperties;
import java.net.URI;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ChecksumMode;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/** S3 storage port using versioned objects and short-lived, key-scoped presigned URLs. */
@Component
public class S3DocumentAdapter implements DocumentStoragePresignPort {
    static final Duration MAX_PRESIGN_DURATION = Duration.ofMinutes(5);

    private final S3Client s3;
    private final S3Presigner presigner;
    private final String bucket;

    public S3DocumentAdapter(S3Client s3, S3Presigner presigner, AppProperties properties) {
        this.s3 = s3;
        this.presigner = presigner;
        this.bucket = properties.getStorage().getBucket();
    }

    @Override
    public URI presignUpload(java.util.UUID fileId, java.util.UUID documentId, Duration validity) {
        Duration duration = presignDuration(validity);
        String key = objectKey(fileId, documentId);
        var request = PutObjectPresignRequest.builder()
                .signatureDuration(duration)
                .putObjectRequest(
                        PutObjectRequest.builder().bucket(bucket).key(key).build())
                .build();
        return URI.create(presigner.presignPutObject(request).url().toString());
    }

    @Override
    public URI presignDownload(DocumentAccessAuthorization authorizedAccess, Duration validity) {
        if (authorizedAccess == null) {
            throw new IllegalArgumentException("An authorized document access is required");
        }
        Duration duration = presignDuration(validity);
        var access = authorizedAccess.accessRecord();
        String key = objectKey(access.fileId(), access.documentId());
        var request = GetObjectPresignRequest.builder()
                .signatureDuration(duration)
                .getObjectRequest(
                        GetObjectRequest.builder().bucket(bucket).key(key).build())
                .build();
        return URI.create(presigner.presignGetObject(request).url().toString());
    }

    @Override
    public UploadedDocumentMetadata uploadedMetadata(String objectKey) {
        if (objectKey == null || !objectKey.matches("files/[0-9a-fA-F-]{36}/[0-9a-fA-F-]{36}")) {
            throw new IllegalArgumentException("Uploaded object key is invalid");
        }
        try {
            var head = s3.headObject(HeadObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .checksumMode(ChecksumMode.ENABLED)
                    .build());
            String checksum = head.checksumSHA256();
            if (checksum == null && head.metadata() != null) {
                checksum = head.metadata().get("sha256");
            }
            if (checksum != null && checksum.matches("[0-9a-fA-F]{64}")) {
                return new UploadedDocumentMetadata(head.versionId(), checksum);
            }
            if (checksum != null) {
                return new UploadedDocumentMetadata(
                        head.versionId(),
                        HexFormat.of().formatHex(Base64.getDecoder().decode(checksum)));
            }
            // A presigned PUT cannot force the client to send a checksum, so hash the stored object instead.
            return new UploadedDocumentMetadata(head.versionId(), sha256Of(objectKey, head.versionId()));
        } catch (S3Exception exception) {
            throw exception;
        }
    }

    private String sha256Of(String objectKey, String versionId) {
        var request = GetObjectRequest.builder().bucket(bucket).key(objectKey);
        if (versionId != null) {
            request.versionId(versionId);
        }
        try (var stream = s3.getObject(request.build())) {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = stream.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.io.IOException | java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Could not compute the SHA-256 of the uploaded document", exception);
        }
    }

    public static String objectKey(java.util.UUID fileId, java.util.UUID documentId) {
        if (fileId == null || documentId == null) {
            throw new IllegalArgumentException("File and document IDs are required");
        }
        return "files/" + fileId + "/" + documentId;
    }

    private static Duration presignDuration(Duration requested) {
        if (requested == null || requested.isNegative() || requested.isZero()) {
            throw new IllegalArgumentException("Presigned URL validity must be positive");
        }
        return requested.compareTo(MAX_PRESIGN_DURATION) > 0 ? MAX_PRESIGN_DURATION : requested;
    }
}

package com.solidariaplus.membership.membermanagement.infrastructure.storage;

import com.solidariaplus.membership.membermanagement.domain.error.InvalidRestrictedListException;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListStoragePort;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/** The bucket of restricted lists: written through a presigned PUT and read only by this service. */
@Component
public class S3RestrictedListStorageAdapter implements RestrictedListStoragePort {
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Duration CALL_TIMEOUT = Duration.ofSeconds(10);

    private final S3Client s3;
    private final S3Presigner presigner;
    private final String bucket;

    public S3RestrictedListStorageAdapter(
            S3Client s3, S3Presigner presigner, @Value("${app.restricted-lists.bucket}") String bucket) {
        this.s3 = s3;
        this.presigner = presigner;
        this.bucket = bucket;
    }

    @Override
    public String presignUpload(String objectKey, String contentType, Duration validity) {
        PutObjectRequest upload = PutObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .contentType(contentType)
                .build();
        PutObjectPresignRequest request = PutObjectPresignRequest.builder()
                .signatureDuration(validity)
                .putObjectRequest(upload)
                .build();
        return presigner.presignPutObject(request).url().toString();
    }

    @Override
    public Optional<byte[]> read(String objectKey) {
        try {
            long size = s3.headObject(HeadObjectRequest.builder()
                            .bucket(bucket)
                            .key(objectKey)
                            .overrideConfiguration(call -> call.apiCallTimeout(CALL_TIMEOUT))
                            .build())
                    .contentLength();
            if (size > MAX_BYTES) {
                throw new InvalidRestrictedListException("TOO_LARGE");
            }
            return Optional.of(s3.getObjectAsBytes(GetObjectRequest.builder()
                            .bucket(bucket)
                            .key(objectKey)
                            .overrideConfiguration(call -> call.apiCallTimeout(CALL_TIMEOUT))
                            .build())
                    .asByteArray());
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }
}

package com.solidariaplus.membership.membermanagement.infrastructure.storage;

import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListStoragePort;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

@Component
public class S3RestrictedListStorageAdapter implements RestrictedListStoragePort {
    private final S3Presigner presigner;
    private final String bucket;

    public S3RestrictedListStorageAdapter(
            S3Presigner presigner, @Value("${app.restricted-lists.bucket}") String bucket) {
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
}

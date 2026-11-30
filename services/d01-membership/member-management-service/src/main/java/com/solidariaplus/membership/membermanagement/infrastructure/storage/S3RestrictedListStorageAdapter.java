package com.solidariaplus.membership.membermanagement.infrastructure.storage;

import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListStoragePort;
import java.net.URL;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

@Component
public class S3RestrictedListStorageAdapter implements RestrictedListStoragePort {

    private final String bucketName;

    private final S3Presigner s3Presigner;

    public S3RestrictedListStorageAdapter(
            S3Presigner s3Presigner, @Value("${aws.s3.restricted-lists-bucket:restricted-lists}") String bucketName) {
        this.s3Presigner = s3Presigner;
        this.bucketName = bucketName;
    }

    @Override
    public String generatePresignedUploadUrl(String filename, String contentType, UUID listId, Instant expiresAt) {
        String key = "restricted-lists/" + listId + ".csv";

        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .contentType(contentType)
                .build();

        PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(java.time.Duration.between(Instant.now(), expiresAt))
                .putObjectRequest(putObjectRequest)
                .build();

        URL presignedUrl = s3Presigner.presignPutObject(presignRequest).url();
        return presignedUrl.toString();
    }
}

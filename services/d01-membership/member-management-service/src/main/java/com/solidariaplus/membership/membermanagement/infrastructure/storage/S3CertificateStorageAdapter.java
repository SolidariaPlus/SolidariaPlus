package com.solidariaplus.membership.membermanagement.infrastructure.storage;

import com.solidariaplus.membership.membermanagement.domain.port.output.CertificateStoragePort;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

/** The bucket is private; a presigned GET is the only way a client reads a document. */
@Component
public class S3CertificateStorageAdapter implements CertificateStoragePort {
    private static final String PDF = "application/pdf";
    private static final Duration UPLOAD_TIMEOUT = Duration.ofSeconds(10);

    private final S3Client s3;
    private final S3Presigner presigner;
    private final String bucket;

    public S3CertificateStorageAdapter(
            S3Client s3, S3Presigner presigner, @Value("${app.certificates.bucket}") String bucket) {
        this.s3 = s3;
        this.presigner = presigner;
        this.bucket = bucket;
    }

    @Override
    public void store(String objectKey, byte[] pdf) {
        s3.putObject(
                PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(objectKey)
                        .contentType(PDF)
                        // The SDK has no overall timeout of its own.
                        .overrideConfiguration(call -> call.apiCallTimeout(UPLOAD_TIMEOUT))
                        .build(),
                RequestBody.fromBytes(pdf));
    }

    @Override
    public String presignDownload(String objectKey, String fileName, Duration validity) {
        GetObjectRequest download = GetObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .responseContentType(PDF)
                .responseContentDisposition("attachment; filename=\"" + fileName + "\"")
                .build();
        return presigner
                .presignGetObject(GetObjectPresignRequest.builder()
                        .signatureDuration(validity)
                        .getObjectRequest(download)
                        .build())
                .url()
                .toString();
    }
}

package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentAccessAuthorization;
import java.net.URI;
import java.time.Duration;
import java.util.UUID;

public interface DocumentStoragePresignPort {
    URI presignUpload(UUID fileId, UUID documentId, Duration validity);

    URI presignDownload(DocumentAccessAuthorization authorizedAccess, Duration validity);

    UploadedDocumentMetadata uploadedMetadata(String objectKey);

    record UploadedDocumentMetadata(String versionId, String sha256) {
        public UploadedDocumentMetadata {
            if (versionId == null || versionId.isBlank() || sha256 == null || !sha256.matches("[0-9a-fA-F]{64}")) {
                throw new DomainException(ErrorCode.VALIDATION_FAILED, "Uploaded document metadata is invalid");
            }
        }
    }
}

package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentAccessAuthorization;
import java.net.URI;
import java.time.Duration;
import java.util.UUID;

public interface DocumentStoragePresignPort {
    URI presignUpload(UUID fileId, UUID documentId, Duration validity);

    URI presignDownload(DocumentAccessAuthorization authorizedAccess, Duration validity);
}

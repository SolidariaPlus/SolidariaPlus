package com.solidariaplus.membership.smartkyconboarding.application.port.input;

import com.solidariaplus.membership.smartkyconboarding.application.dto.DocumentDownloadDto;
import java.util.UUID;

/**
 * Input port for issuing a presigned document download URL after the access record.
 */
public interface GetDocumentDownloadUseCase {

    DocumentDownloadDto getDownloadUrl(UUID documentId, String actorSub, String actorRole);
}

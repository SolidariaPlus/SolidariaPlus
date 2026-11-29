package com.solidariaplus.membership.membermanagement.domain.port.in;

import com.solidariaplus.membership.membermanagement.domain.model.RestrictedListUploadRequest;
import java.util.UUID;

public interface RequestRestrictedListUploadUseCase {
    RestrictedListUploadRequest requestRestrictedListUpload(String filename, String contentType, UUID uploadedBySub);
}

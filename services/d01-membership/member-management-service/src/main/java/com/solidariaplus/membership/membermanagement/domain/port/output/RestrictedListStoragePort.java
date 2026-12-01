package com.solidariaplus.membership.membermanagement.domain.port.output;

import java.time.Duration;

public interface RestrictedListStoragePort {
    String presignUpload(String objectKey, String contentType, Duration validity);
}

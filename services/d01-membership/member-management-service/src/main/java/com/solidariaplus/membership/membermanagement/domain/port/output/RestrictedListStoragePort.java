package com.solidariaplus.membership.membermanagement.domain.port.output;

import java.time.Duration;
import java.util.Optional;

public interface RestrictedListStoragePort {
    String presignUpload(String objectKey, String contentType, Duration validity);

    /**
     * The uploaded content, empty while nothing has been uploaded. Throws
     * InvalidRestrictedListException when the object is too large.
     */
    Optional<byte[]> read(String objectKey);
}

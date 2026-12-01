package com.solidariaplus.membership.membermanagement.domain.port.output;

import java.time.Duration;

/** Private object storage of the certificate documents. */
public interface CertificateStoragePort {
    void store(String objectKey, byte[] pdf);

    /** URL that downloads the object as {@code fileName} and stops working after {@code validity}. */
    String presignDownload(String objectKey, String fileName, Duration validity);
}

package com.solidariaplus.membership.smartkyconboarding.application.observability;

import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import java.time.Duration;

/** PII-free metrics contract consumed by application services. */
public interface KycMetrics {
    void kycFileOpened();

    void bondCertified();

    void bondRejected(String reasonCode);

    void documentProcessed(ExtractionMode mode, boolean fallbackUsed);

    void documentProcessingDuration(Duration duration);

    void accessRecordFailed();
}

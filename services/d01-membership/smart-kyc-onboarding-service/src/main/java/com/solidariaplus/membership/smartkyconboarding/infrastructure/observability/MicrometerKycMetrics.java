package com.solidariaplus.membership.smartkyconboarding.infrastructure.observability;

import com.solidariaplus.membership.smartkyconboarding.application.observability.KycMetrics;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;

/** Micrometer implementation. Tags are bounded enums only: no member, file or document identifiers. */
public final class MicrometerKycMetrics implements KycMetrics {
    private final MeterRegistry registry;
    private final Timer processing;

    public MicrometerKycMetrics(MeterRegistry registry) {
        this.registry = registry;
        this.processing = Timer.builder("kyc.document.processing.duration")
                .publishPercentileHistogram()
                .register(registry);
    }

    @Override
    public void kycFileOpened() {
        registry.counter("kyc.file.opened").increment();
    }

    @Override
    public void bondCertified() {
        registry.counter("kyc.bond.certified").increment();
    }

    @Override
    public void bondRejected(String reasonCode) {
        registry.counter("kyc.bond.rejected", "reason", reasonCode == null ? "NONE" : reasonCode)
                .increment();
    }

    @Override
    public void documentProcessed(ExtractionMode mode, boolean fallbackUsed) {
        registry.counter("kyc.document.processed", "mode", mode.name(), "fallback", String.valueOf(fallbackUsed))
                .increment();
    }

    @Override
    public void documentProcessingDuration(Duration duration) {
        processing.record(duration);
    }

    @Override
    public void accessRecordFailed() {
        registry.counter("kyc.access.record.failed").increment();
    }
}

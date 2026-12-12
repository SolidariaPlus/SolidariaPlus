package com.solidariaplus.membership.smartkyconboarding.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.UuidV7;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.observability.MicrometerKycMetrics;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.time.UuidV7Generator;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

class ProductionAdaptersTest {

    @Test
    void generatedIdsAreUuidV7WithTheClockTimestamp() {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        var generator = new UuidV7Generator(Clock.fixed(now, ZoneOffset.UTC));

        var id = generator.newUuidV7();

        assertThat(UuidV7.require(id, "id")).isEqualTo(id);
        assertThat(id.variant()).isEqualTo(2);
        assertThat(id.getMostSignificantBits() >>> 16).isEqualTo(now.toEpochMilli());
    }

    @Test
    void generatedIdsDoNotRepeat() {
        var generator = new UuidV7Generator();
        var ids = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            ids.add(generator.newUuidV7());
        }
        assertThat(ids).hasSize(1_000);
    }

    @Test
    void metricsUseOnlyBoundedTags() {
        var registry = new SimpleMeterRegistry();
        var metrics = new MicrometerKycMetrics(registry);

        metrics.kycFileOpened();
        metrics.bondCertified();
        metrics.bondRejected("EVIDENCE_MISSING");
        metrics.bondRejected(null);
        metrics.documentProcessed(ExtractionMode.AI_ASSISTED, true);
        metrics.documentProcessingDuration(Duration.ofMillis(250));
        metrics.accessRecordFailed();

        assertThat(registry.get("kyc.file.opened").counter().count()).isEqualTo(1);
        assertThat(registry.get("kyc.bond.certified").counter().count()).isEqualTo(1);
        assertThat(registry.get("kyc.bond.rejected")
                        .tag("reason", "EVIDENCE_MISSING")
                        .counter()
                        .count())
                .isEqualTo(1);
        assertThat(registry.get("kyc.bond.rejected")
                        .tag("reason", "NONE")
                        .counter()
                        .count())
                .isEqualTo(1);
        assertThat(registry.get("kyc.document.processed")
                        .tag("fallback", "true")
                        .counter()
                        .count())
                .isEqualTo(1);
        assertThat(registry.get("kyc.document.processing.duration").timer().count())
                .isEqualTo(1);
        assertThat(registry.get("kyc.access.record.failed").counter().count()).isEqualTo(1);
    }
}

package com.solidariaplus.membership.smartkyconboarding.application.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Application-level metrics for KYC operations.
 */
@Component
public class KycMetrics {

    private static final String SERVICE_TAG = "service";
    private static final String SERVICE_VALUE = "smart-kyc-onboarding-service";
    private static final String MEMBER_ID_TAG = "memberId";
    private static final String REASON_CODE_TAG = "reasonCode";

    private final MeterRegistry registry;
    private final ConcurrentHashMap<String, Counter> counters = new ConcurrentHashMap<>();

    public KycMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void kycFileOpened(String memberId) {
        counter("smart.kyc.file.opened", MEMBER_ID_TAG, memberId).increment();
    }

    public void bondCertified(String memberId) {
        counter("smart.kyc.bond.certified", MEMBER_ID_TAG, memberId).increment();
    }

    public void bondRejected(String memberId, String reasonCode) {
        counter("smart.kyc.bond.rejected", MEMBER_ID_TAG, memberId, REASON_CODE_TAG, reasonCode)
                .increment();
    }

    private Counter counter(String name, String... extraTags) {
        return counters.computeIfAbsent(name, k -> {
            var tags = new String[2 + extraTags.length];
            tags[0] = SERVICE_TAG;
            tags[1] = SERVICE_VALUE;
            System.arraycopy(extraTags, 0, tags, 2, extraTags.length);
            return registry.counter(k, tags);
        });
    }
}

package com.solidariaplus.membership.membermanagement.infrastructure.messaging;

import java.util.UUID;
import org.slf4j.MDC;

/** Correlation of the request or record being processed by this thread (KAN-15 section 3.3). */
final class CorrelationContext {
    private static final ThreadLocal<Ids> CURRENT = new ThreadLocal<>();

    /** {@code causationId} is {@code null} for a flow started by a request. */
    record Ids(UUID correlationId, UUID causationId) {}

    private CorrelationContext() {}

    static void set(UUID correlationId, UUID causationId) {
        CURRENT.set(new Ids(correlationId, causationId));
        MDC.put("correlation_id", String.valueOf(correlationId));
    }

    static Ids current() {
        return CURRENT.get();
    }

    static void clear() {
        CURRENT.remove();
        MDC.remove("correlation_id");
    }
}

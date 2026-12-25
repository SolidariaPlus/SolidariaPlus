package com.solidariaplus.savings.interestandcontributions.application.port.output;

import java.time.Instant;

/** Audit records for MS-15. */
public interface AuditPort {

    record Entry(
            String action,
            String actor,
            String actorRole,
            String entityType,
            String entityId,
            Long amountCents,
            Instant at) {}

    void record(Entry entry);
}

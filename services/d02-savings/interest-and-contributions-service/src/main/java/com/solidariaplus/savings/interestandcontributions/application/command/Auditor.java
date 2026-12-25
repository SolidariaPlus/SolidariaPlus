package com.solidariaplus.savings.interestandcontributions.application.command;

import com.solidariaplus.savings.interestandcontributions.application.port.output.AuditPort;
import java.time.Clock;

/** Audit records of what users and jobs changed. */
final class Auditor {

    static final String SERVICE = "interest-and-contributions-service";

    private final AuditPort audit;
    private final Clock clock;

    Auditor(AuditPort audit, Clock clock) {
        this.audit = audit;
        this.clock = clock;
    }

    void system(String action, String entityType, String entityId, Long amountCents) {
        record(action, SERVICE, "SYSTEM", entityType, entityId, amountCents);
    }

    void board(String action, String actor, String entityType, String entityId, Long amountCents) {
        record(action, actor, "BOARD", entityType, entityId, amountCents);
    }

    private void record(String action, String actor, String role, String type, String id, Long amountCents) {
        audit.record(new AuditPort.Entry(action, actor, role, type, id, amountCents, clock.instant()));
    }
}

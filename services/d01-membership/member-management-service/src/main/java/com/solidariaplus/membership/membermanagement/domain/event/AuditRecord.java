package com.solidariaplus.membership.membermanagement.domain.event;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;

/**
 * AuditRecord of KAN-15 section 5.1, read by MS-15 from the restricted topic audit.records.
 * {@code amountCents} is optional (settlement-related actions only) and omitted from the payload when null.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuditRecord(
        UUID recordId,
        String recordType,
        String action,
        String actorSub,
        String actorRole,
        String entityType,
        String entityId,
        Long amountCents,
        String outcome,
        Instant occurredAt)
        implements DomainEvent {

    @Override
    public String key() {
        return entityId;
    }

    @Override
    public String topic() {
        return "audit.records";
    }

    @Override
    public String context() {
        return "compliance";
    }
}

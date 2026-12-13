package com.solidariaplus.membership.smartkyconboarding.domain.model;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import java.time.Instant;
import java.util.UUID;

/** PII-free audit payload; actorSub is an opaque identity-provider subject. */
public record AuditRecord(
        UUID recordId,
        String recordType,
        String action,
        String actorSub,
        ActorRole actorRole,
        String entityType,
        UUID entityId,
        String outcome,
        Instant occurredAt) {

    public AuditRecord {
        UuidV7.require(recordId, "recordId");
        UuidV7.require(entityId, "entityId");
        if (recordType == null
                || action == null
                || actorSub == null
                || actorSub.isBlank()
                || actorRole == null
                || entityType == null
                || outcome == null
                || occurredAt == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Audit record fields are required");
        }
    }
}

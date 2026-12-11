package com.solidariaplus.membership.smartkyconboarding.domain.event;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.AuditRecord;
import com.solidariaplus.membership.smartkyconboarding.domain.model.UuidV7;
import java.time.Instant;
import java.util.UUID;

public record KycDocumentAccessed(UUID eventId, AuditRecord auditRecord) implements DomainEvent {
    public KycDocumentAccessed {
        UuidV7.require(eventId, "eventId");
        if (auditRecord == null || !"KYC_DOCUMENT_ACCESSED".equals(auditRecord.action())) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "A KYC document access audit record is required");
        }
    }

    @Override
    public Instant occurredAt() {
        return auditRecord.occurredAt();
    }
}

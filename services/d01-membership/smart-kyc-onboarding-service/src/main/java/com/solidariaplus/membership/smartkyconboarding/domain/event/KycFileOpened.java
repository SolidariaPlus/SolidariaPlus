package com.solidariaplus.membership.smartkyconboarding.domain.event;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.UuidV7;
import java.time.Instant;
import java.util.UUID;

public record KycFileOpened(UUID eventId, UUID kycFileId, UUID memberId, Instant occurredAt) implements DomainEvent {
    public KycFileOpened {
        UuidV7.require(eventId, "eventId");
        UuidV7.require(kycFileId, "kycFileId");
        UuidV7.require(memberId, "memberId");
        if (occurredAt == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "occurredAt is required");
        }
    }
}

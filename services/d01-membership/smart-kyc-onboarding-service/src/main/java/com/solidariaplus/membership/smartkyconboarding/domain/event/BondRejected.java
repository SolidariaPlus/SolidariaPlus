package com.solidariaplus.membership.smartkyconboarding.domain.event;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondReasonCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.UuidV7;
import java.time.Instant;
import java.util.UUID;

public record BondRejected(UUID eventId, UUID memberId, UUID kycFileId, BondReasonCode reasonCode, Instant occurredAt)
        implements DomainEvent {
    public BondRejected {
        UuidV7.require(eventId, "eventId");
        UuidV7.require(memberId, "memberId");
        UuidV7.require(kycFileId, "kycFileId");
        if (reasonCode == null || occurredAt == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Bond rejection event fields are required");
        }
    }

    public Instant decidedAt() {
        return occurredAt;
    }
}

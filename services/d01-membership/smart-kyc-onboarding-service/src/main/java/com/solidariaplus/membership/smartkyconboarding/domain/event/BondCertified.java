package com.solidariaplus.membership.smartkyconboarding.domain.event;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.UuidV7;
import java.time.Instant;
import java.util.UUID;

public record BondCertified(UUID eventId, UUID memberId, UUID kycFileId, BondType bondType, Instant occurredAt)
        implements DomainEvent {
    public BondCertified {
        UuidV7.require(eventId, "eventId");
        UuidV7.require(memberId, "memberId");
        UuidV7.require(kycFileId, "kycFileId");
        if (bondType == null || occurredAt == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Bond certification event fields are required");
        }
    }

    public Instant decidedAt() {
        return occurredAt;
    }
}

package com.solidariaplus.membership.smartkyconboarding.domain.event;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Audience;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.UuidV7;
import java.time.Instant;
import java.util.UUID;

public record KycFileReady(
        UUID eventId,
        UUID kycFileId,
        UUID memberId,
        ExtractionMode extractionMode,
        Instant occurredAt,
        Audience audience)
        implements DomainEvent {
    public KycFileReady {
        UuidV7.require(eventId, "eventId");
        UuidV7.require(kycFileId, "kycFileId");
        UuidV7.require(memberId, "memberId");
        if (extractionMode == null || occurredAt == null || audience == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Ready event fields are required");
        }
    }

    public Instant readyAt() {
        return occurredAt;
    }
}

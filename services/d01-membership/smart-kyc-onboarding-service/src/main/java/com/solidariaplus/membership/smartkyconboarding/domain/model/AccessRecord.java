package com.solidariaplus.membership.smartkyconboarding.domain.model;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import java.time.Instant;
import java.util.UUID;

public record AccessRecord(
        UUID accessId,
        UUID fileId,
        UUID documentId,
        String actorSub,
        ActorRole actorRole,
        AccessChannel channel,
        String grantId,
        Instant accessedAt) {

    public AccessRecord {
        UuidV7.require(accessId, "accessId");
        UuidV7.require(fileId, "fileId");
        UuidV7.require(documentId, "documentId");
        if (actorSub == null || actorSub.isBlank() || actorRole == null || channel == null || accessedAt == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Access record fields are required");
        }
        if ((actorRole == ActorRole.SUPERVISOR || actorRole == ActorRole.EXTERNAL_CONSULTANT)
                && (grantId == null || grantId.isBlank())) {
            throw new DomainException(
                    ErrorCode.SUPERVISION_GRANT_INVALID, "Supervised document access requires a grant");
        }
    }
}

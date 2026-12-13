package com.solidariaplus.membership.smartkyconboarding.application.query;

import java.util.UUID;

public record GetKycFileQuery(UUID kycFileId, String actorSub, String actorRole, String supervisionGrantId) {
    public GetKycFileQuery(UUID kycFileId, String actorSub, String actorRole) {
        this(kycFileId, actorSub, actorRole, null);
    }
}

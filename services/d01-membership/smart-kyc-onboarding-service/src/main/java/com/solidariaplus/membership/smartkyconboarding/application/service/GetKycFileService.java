package com.solidariaplus.membership.smartkyconboarding.application.service;

import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.GetKycFileUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.query.GetKycFileQuery;
import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ActorRole;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.ClockPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.CurrentActorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileDomainService;
import java.util.UUID;

public final class GetKycFileService implements GetKycFileUseCase {
    private final KycFileDomainService kycFiles;
    private final CurrentActorPort currentActor;
    private final ClockPort clock;

    public GetKycFileService(KycFileDomainService kycFiles, CurrentActorPort currentActor, ClockPort clock) {
        this.kycFiles = kycFiles;
        this.currentActor = currentActor;
        this.clock = clock;
    }

    @Override
    public KycFileDto get(UUID kycFileId, String actorSub, String actorRole) {
        return get(new GetKycFileQuery(kycFileId, actorSub, actorRole));
    }

    @Override
    public KycFileDto get(GetKycFileQuery query) {
        KycFile file = kycFiles.requireExists(query.kycFileId());
        String authenticatedSub =
                currentActor.actorSub().orElseThrow(() -> new DomainException(ErrorCode.FORBIDDEN, "Actor required"));
        String authenticatedRole = currentActor
                .actorRole()
                .orElseThrow(() -> new DomainException(ErrorCode.FORBIDDEN, "Actor role required"));
        if (conflicts(query.actorSub(), authenticatedSub) || conflicts(query.actorRole(), authenticatedRole)) {
            throw new DomainException(ErrorCode.FORBIDDEN, "Actor does not match the authenticated principal");
        }
        if (authenticatedSub.isBlank() || authenticatedRole.isBlank()) {
            throw new DomainException(ErrorCode.FORBIDDEN, "Authenticated actor and role are required");
        }

        ActorRole role;
        try {
            role = ActorRole.valueOf(authenticatedRole);
        } catch (IllegalArgumentException exception) {
            throw new DomainException(ErrorCode.FORBIDDEN, "Actor role is not permitted");
        }
        boolean grantRequired = role == ActorRole.SUPERVISOR
                || role == ActorRole.EXTERNAL_CONSULTANT
                || query.supervisionGrantId() != null;
        if (grantRequired) {
            String grantId = query.supervisionGrantId();
            if (grantId == null
                    || grantId.isBlank()
                    || !currentActor.hasValidSupervisionGrant(
                            authenticatedSub, grantId, file.memberId(), clock.now())) {
                throw new DomainException(ErrorCode.SUPERVISION_GRANT_INVALID, "A valid supervision grant is required");
            }
        } else if (role != ActorRole.TELLER && role != ActorRole.BOARD) {
            throw new DomainException(ErrorCode.FORBIDDEN, "Actor role is not permitted");
        }
        return KycFileDtoMapper.from(file);
    }

    private static boolean conflicts(String requested, String authenticated) {
        return requested != null && authenticated != null && !requested.equals(authenticated);
    }
}

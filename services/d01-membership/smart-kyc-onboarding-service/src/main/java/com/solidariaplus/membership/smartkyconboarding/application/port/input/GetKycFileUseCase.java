package com.solidariaplus.membership.smartkyconboarding.application.port.input;

import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import com.solidariaplus.membership.smartkyconboarding.application.query.GetKycFileQuery;
import java.util.UUID;

/**
 * Input port for reading a KYC file (review).
 */
public interface GetKycFileUseCase {

    KycFileDto get(UUID kycFileId, String actorSub, String actorRole);

    default KycFileDto get(UUID kycFileId, String actorSub, String actorRole, String supervisionGrantId) {
        return get(new GetKycFileQuery(kycFileId, actorSub, actorRole, supervisionGrantId));
    }

    default KycFileDto get(GetKycFileQuery query) {
        return get(query.kycFileId(), query.actorSub(), query.actorRole());
    }
}

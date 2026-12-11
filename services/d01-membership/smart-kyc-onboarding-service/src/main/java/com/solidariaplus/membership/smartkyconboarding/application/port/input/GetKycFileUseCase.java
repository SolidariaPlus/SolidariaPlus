package com.solidariaplus.membership.smartkyconboarding.application.port.input;

import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import java.util.UUID;

/**
 * Input port for reading a KYC file (review).
 */
public interface GetKycFileUseCase {

    KycFileDto get(UUID kycFileId, String actorSub, String actorRole);
}

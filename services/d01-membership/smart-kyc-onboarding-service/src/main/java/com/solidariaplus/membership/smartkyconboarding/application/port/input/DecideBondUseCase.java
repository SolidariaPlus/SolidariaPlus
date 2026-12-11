package com.solidariaplus.membership.smartkyconboarding.application.port.input;

import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import java.util.UUID;

/**
 * Input port for the Board bond decision.
 */
public interface DecideBondUseCase {

    KycFileDto decide(
            UUID kycFileId, String bondType, String decision, java.util.List<String> reasonCodes, String actorSub);
}

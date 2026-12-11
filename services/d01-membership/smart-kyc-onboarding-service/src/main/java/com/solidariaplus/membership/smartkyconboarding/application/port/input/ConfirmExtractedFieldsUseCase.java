package com.solidariaplus.membership.smartkyconboarding.application.port.input;

import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import java.util.UUID;

/**
 * Input port for confirming extracted identity fields.
 */
public interface ConfirmExtractedFieldsUseCase {

    KycFileDto confirm(
            UUID kycFileId,
            String names,
            String idNumber,
            java.time.Instant birthDate,
            java.time.Instant expiryDate,
            boolean checkDigitValid,
            String actorSub);
}

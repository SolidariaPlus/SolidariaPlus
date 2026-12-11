package com.solidariaplus.membership.smartkyconboarding.application.port.input;

import com.solidariaplus.membership.smartkyconboarding.application.command.ConfirmExtractedFieldsCommand;
import com.solidariaplus.membership.smartkyconboarding.application.command.ManualDocumentCaptureCommand;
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

    default KycFileDto captureFailedDocument(ManualDocumentCaptureCommand command) {
        throw new UnsupportedOperationException("Manual document capture is not supported");
    }

    default KycFileDto confirm(ConfirmExtractedFieldsCommand command) {
        return confirm(
                command.kycFileId(),
                command.names(),
                command.idNumber(),
                command.birthDate(),
                command.expiryDate(),
                command.checkDigitValid(),
                command.actorSub());
    }
}

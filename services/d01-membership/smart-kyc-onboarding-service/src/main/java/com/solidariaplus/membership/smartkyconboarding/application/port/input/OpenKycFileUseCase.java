package com.solidariaplus.membership.smartkyconboarding.application.port.input;

import com.solidariaplus.membership.smartkyconboarding.application.command.OpenKycFileCommand;
import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import java.util.UUID;

/**
 * Input port for opening a KYC file.
 */
public interface OpenKycFileUseCase {

    KycFileDto open(UUID memberId, String extractionMode, String actorSub);

    default KycFileDto open(OpenKycFileCommand command) {
        return open(
                command.memberId(),
                command.extractionMode() == null
                        ? null
                        : command.extractionMode().name(),
                command.actorSub());
    }
}

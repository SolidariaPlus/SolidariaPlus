package com.solidariaplus.membership.smartkyconboarding.application.port.input;

import com.solidariaplus.membership.smartkyconboarding.application.command.RevokeSessionCommand;

public interface RevokeSessionUseCase {
    void revoke(RevokeSessionCommand command);
}

package com.solidariaplus.membership.smartkyconboarding.application.service;

import com.solidariaplus.membership.smartkyconboarding.application.command.RevokeSessionCommand;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.RevokeSessionUseCase;
import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.SessionRevocation;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.SessionRevocationPort;

public final class RevokeSessionService implements RevokeSessionUseCase {
    private final SessionRevocationPort revocations;

    public RevokeSessionService(SessionRevocationPort revocations) {
        this.revocations = revocations;
    }

    @Override
    public void revoke(RevokeSessionCommand command) {
        SessionRevocation.Scope scope;
        SessionRevocation.Reason reason;
        try {
            scope = SessionRevocation.Scope.valueOf(command.scope());
            reason = SessionRevocation.Reason.valueOf(command.reason());
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Session revocation data is invalid");
        }
        revocations.recordRevocation(new SessionRevocation(
                command.eventId(),
                command.subject(),
                command.sessionId(),
                scope,
                reason,
                command.revokedAt(),
                command.tokensExpireBy()));
    }
}

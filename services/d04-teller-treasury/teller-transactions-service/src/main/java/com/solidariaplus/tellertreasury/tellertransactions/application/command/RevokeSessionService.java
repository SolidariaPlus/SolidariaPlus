package com.solidariaplus.tellertreasury.tellertransactions.application.command;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RevokeSessionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.RevokedSessionPort;
import java.time.Clock;

/** Naturally idempotent, so it keeps no processed event. */
public final class RevokeSessionService implements RevokeSessionUseCase {

    private final RevokedSessionPort revokedSessions;
    private final Clock clock;

    public RevokeSessionService(RevokedSessionPort revokedSessions, Clock clock) {
        this.revokedSessions = revokedSessions;
        this.clock = clock;
    }

    @Override
    public void revoke(Command command) {
        if (!command.expiresAt().isAfter(clock.instant())) {
            return;
        }
        if (command.sessionId() != null) {
            revokedSessions.revokeSession(command.sessionId(), command.expiresAt());
        } else {
            revokedSessions.revokeSubject(command.subject(), command.revokedAt(), command.expiresAt());
        }
    }
}

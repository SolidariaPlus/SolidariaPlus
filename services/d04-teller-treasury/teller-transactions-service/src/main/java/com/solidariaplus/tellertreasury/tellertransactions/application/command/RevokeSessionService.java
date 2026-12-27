package com.solidariaplus.tellertreasury.tellertransactions.application.command;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RevokeSessionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ProcessedEventPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.RevokedSessionPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.UnitOfWorkPort;
import java.time.Instant;
import java.util.UUID;

public final class RevokeSessionService implements RevokeSessionUseCase {

    private final UnitOfWorkPort unitOfWork;
    private final RevokedSessionPort revokedSessions;
    private final ProcessedEventPort processedEvents;

    public RevokeSessionService(
            UnitOfWorkPort unitOfWork, RevokedSessionPort revokedSessions, ProcessedEventPort processedEvents) {
        this.unitOfWork = unitOfWork;
        this.revokedSessions = revokedSessions;
        this.processedEvents = processedEvents;
    }

    @Override
    public void revoke(UUID eventId, String sessionId, Instant expiresAt) {
        unitOfWork.run(() -> {
            if (processedEvents.markProcessed(eventId, "SessionRevoked")) {
                revokedSessions.revoke(sessionId, expiresAt);
            }
        });
    }
}

package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import java.time.Instant;
import java.util.UUID;

public interface RevokeSessionUseCase {

    void revoke(UUID eventId, String sessionId, Instant expiresAt);
}

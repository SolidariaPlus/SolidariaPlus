package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import java.time.Instant;

public interface RevokedSessionPort {

    void revoke(String sessionId, Instant expiresAt);

    boolean isRevoked(String sessionId);
}

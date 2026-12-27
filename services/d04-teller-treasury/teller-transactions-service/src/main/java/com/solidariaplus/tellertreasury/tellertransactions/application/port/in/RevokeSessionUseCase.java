package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import java.time.Instant;

/** A revocation published by MS-17 (ADR-083). */
public interface RevokeSessionUseCase {

    /** One session, or every session of {@code subject} when {@code sessionId} is null. */
    record Command(String sessionId, String subject, Instant revokedAt, Instant expiresAt) {}

    void revoke(Command command);
}

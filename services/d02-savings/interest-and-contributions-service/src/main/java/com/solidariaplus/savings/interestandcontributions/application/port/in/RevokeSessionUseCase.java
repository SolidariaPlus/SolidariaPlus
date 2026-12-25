package com.solidariaplus.savings.interestandcontributions.application.port.in;

import java.time.Instant;

/** Records a revocation published by MS-17 (ADR-083). */
public interface RevokeSessionUseCase {

    /** One session, or every session of {@code subject} when {@code sessionId} is null. */
    record Command(String sessionId, String subject, Instant revokedAt) {}

    void revoke(Command command);
}

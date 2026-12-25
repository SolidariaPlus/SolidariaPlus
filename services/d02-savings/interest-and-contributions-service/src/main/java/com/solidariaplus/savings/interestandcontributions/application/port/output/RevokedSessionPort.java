package com.solidariaplus.savings.interestandcontributions.application.port.output;

import java.time.Instant;

/** Sessions revoked by MS-17 before their tokens expire (ADR-083). */
public interface RevokedSessionPort {

    boolean isRevoked(String sessionId, String subject, Instant issuedAt);

    void save(String sessionId, Instant expiresAt);

    /** Revokes every session of the subject that was issued up to {@code revokedAt}. */
    void saveSubject(String subject, Instant revokedAt, Instant expiresAt);
}

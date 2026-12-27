package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import java.time.Instant;

public interface RevokedSessionPort {

    void revokeSession(String sessionId, Instant expiresAt);

    /** Tokens of the subject issued up to {@code revokedAt}. */
    void revokeSubject(String subject, Instant revokedAt, Instant expiresAt);

    boolean isRevoked(String sessionId, String subject, Instant issuedAt);
}

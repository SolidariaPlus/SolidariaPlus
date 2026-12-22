package com.solidaria.savings.application.port.output;

import java.time.Instant;

public interface RevokedSessionPort {

    boolean isRevoked(String sessionId);

    void save(String sessionId, Instant expiresAt);

    /** True when every session of the subject was revoked after the token was issued ({@code issuedAt}). */
    boolean isSubjectRevoked(String subject, Instant issuedAt);

    /** Revokes every session of the subject that was issued up to {@code revokedAt}. */
    void saveSubject(String subject, Instant revokedAt, Instant expiresAt);

    /** The request is revoked by its session id or, failing that, by its subject. */
    default boolean isRevoked(String sessionId, String subject, Instant issuedAt) {
        return (sessionId != null && isRevoked(sessionId))
                || (subject != null && issuedAt != null && isSubjectRevoked(subject, issuedAt));
    }
}

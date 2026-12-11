package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import java.time.Instant;

public interface SessionRevocationPort {
    boolean isRevoked(String subject, Instant at);

    /**
     * Records the incoming SessionRevoked CloudEvent idempotently. Implementations must make
     * the revocation visible to authorization checks within the contract's five-second SLA.
     */
    void recordRevocation(SessionRevocation revocation);
}

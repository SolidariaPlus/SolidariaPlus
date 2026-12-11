package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import java.time.Instant;

public interface SessionRevocationPort {
    boolean isRevoked(String subject, Instant at);
}

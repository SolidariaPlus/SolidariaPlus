package com.solidaria.savings.application.command;

import com.solidaria.savings.application.port.out.RevokedSessionPort;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use case to revoke a session.
 * Persists revoked session entries with a 10-minute TTL (ADR-083).
 */
@Service
public class RevokeSessionUseCase {

    private final RevokedSessionPort revokedSessionPort;

    public RevokeSessionUseCase(RevokedSessionPort revokedSessionPort) {
        this.revokedSessionPort = revokedSessionPort;
    }

    public record RevokeSessionCommand(String sessionId) {}

    public record RevokeSessionResult(String sessionId, String status, Instant expiresAt) {}

    @Transactional
    public RevokeSessionResult execute(RevokeSessionCommand command) {
        Instant expiry = Instant.now().plus(10, ChronoUnit.MINUTES);
        revokedSessionPort.save(command.sessionId(), expiry);

        return new RevokeSessionResult(command.sessionId(), "REVOKED", expiry);
    }
}

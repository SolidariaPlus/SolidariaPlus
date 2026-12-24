package com.solidaria.savings.application.command;

import com.solidaria.savings.application.port.output.RevokedSessionPort;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records a revoked session id for 10 minutes from its revocation, the lifetime of the longest access token (ADR-083).
 * Every pod consumes {@code SessionRevoked} on its own, so each one rejects the session within seconds. A revocation
 * older than the window is not stored: its tokens have expired already.
 */
@Service
public class RevokeSessionUseCase {

    static final Duration TTL = Duration.ofMinutes(10);

    private final RevokedSessionPort revokedSessionPort;

    public RevokeSessionUseCase(RevokedSessionPort revokedSessionPort) {
        this.revokedSessionPort = revokedSessionPort;
    }

    /**
     * One session ({@code sessionId}) or, when {@code sessionId} is null, every session of {@code subject}.
     * {@code revokedAt} is when the identity service revoked it; null means now.
     */
    public record RevokeSessionCommand(String sessionId, String subject, Instant revokedAt) {

        public RevokeSessionCommand(String sessionId, Instant revokedAt) {
            this(sessionId, null, revokedAt);
        }

        public RevokeSessionCommand(String sessionId) {
            this(sessionId, null, null);
        }

        public static RevokeSessionCommand allSessionsOf(String subject, Instant revokedAt) {
            return new RevokeSessionCommand(null, subject, revokedAt);
        }
    }

    public record RevokeSessionResult(String sessionId, String status, Instant expiresAt) {}

    @Transactional
    public RevokeSessionResult execute(RevokeSessionCommand command) {
        Instant now = Instant.now();
        Instant revokedAt = command.revokedAt() == null ? now : command.revokedAt();
        Instant expiry = revokedAt.plus(TTL);
        String target = command.sessionId() != null ? command.sessionId() : "subject:" + command.subject();
        if (!expiry.isAfter(now)) {
            return new RevokeSessionResult(target, "EXPIRED", expiry);
        }
        if (command.sessionId() != null) {
            revokedSessionPort.save(command.sessionId(), expiry);
        } else {
            revokedSessionPort.saveSubject(command.subject(), revokedAt, expiry);
        }
        return new RevokeSessionResult(target, "REVOKED", expiry);
    }
}

package com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal;

import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/** Stored state of an issued code: only its HMAC is kept. */
public final class CodeChallenge {

    public static final Duration TIME_TO_LIVE = Duration.ofSeconds(120);

    private final byte[] codeHmac;
    private final int failedAttempts;
    private final Instant issuedAt;

    public CodeChallenge(byte[] codeHmac, int failedAttempts, Instant issuedAt) {
        this.codeHmac = codeHmac.clone();
        this.failedAttempts = failedAttempts;
        this.issuedAt = issuedAt;
    }

    public static CodeChallenge issue(byte[] codeHmac, Instant at) {
        return new CodeChallenge(codeHmac, 0, at);
    }

    public CodeAttempt attempt(byte[] candidateHmac, Instant now, LockoutPolicy policy) {
        if (!now.isBefore(expiresAt())) {
            return CodeAttempt.consumed(CodeAttempt.Outcome.EXPIRED);
        }
        if (MessageDigest.isEqual(codeHmac, candidateHmac)) {
            return CodeAttempt.consumed(CodeAttempt.Outcome.VERIFIED);
        }
        int failures = failedAttempts + 1;
        if (failures >= policy.maxAttempts()) {
            return new CodeAttempt(
                    CodeAttempt.Outcome.LOCKED, Optional.empty(), Optional.of(now.plus(policy.lockout())));
        }
        CodeChallenge next = new CodeChallenge(codeHmac, failures, issuedAt);
        return new CodeAttempt(CodeAttempt.Outcome.REJECTED, Optional.of(next), Optional.empty());
    }

    public byte[] codeHmac() {
        return codeHmac.clone();
    }

    public int failedAttempts() {
        return failedAttempts;
    }

    public Instant issuedAt() {
        return issuedAt;
    }

    public Instant expiresAt() {
        return issuedAt.plus(TIME_TO_LIVE);
    }
}

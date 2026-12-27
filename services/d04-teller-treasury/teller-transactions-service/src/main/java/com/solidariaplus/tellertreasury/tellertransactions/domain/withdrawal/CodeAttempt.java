package com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal;

import java.time.Instant;
import java.util.Optional;

/** Result of one try; an empty {@code remaining} means the code must be deleted. */
public record CodeAttempt(Outcome outcome, Optional<CodeChallenge> remaining, Optional<Instant> lockedUntil) {

    public enum Outcome {
        VERIFIED,
        REJECTED,
        LOCKED,
        EXPIRED
    }

    static CodeAttempt consumed(Outcome outcome) {
        return new CodeAttempt(outcome, Optional.empty(), Optional.empty());
    }
}

package com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import java.time.Duration;

public record LockoutPolicy(int maxAttempts, Duration lockout) {

    public LockoutPolicy {
        if (maxAttempts < 1) {
            throw DomainException.invalid("At least one attempt is required");
        }
    }
}

package com.solidariaplus.tellertreasury.tellertransactions.domain.reversal;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.time.Duration;
import java.time.Instant;

public record ReversalPolicy(Duration window) {

    void ensureEligible(Transaction original, Instant now) {
        original.ensureReversible();
        if (now.isAfter(original.completedAt().orElseThrow().plus(window))) {
            throw new DomainException(
                    DomainException.Code.TELLER_REVERSAL_WINDOW_EXPIRED, "The reversal window has expired");
        }
    }
}

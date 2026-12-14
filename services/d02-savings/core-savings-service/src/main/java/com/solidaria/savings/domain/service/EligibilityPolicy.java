package com.solidaria.savings.domain.service;

import com.solidaria.savings.domain.MemberEligibilitySnapshot;
import java.time.Duration;
import java.time.Instant;

/**
 * Evaluates member eligibility for debits. Deposits are always permitted, so they need no check.
 *
 * <p>RN-02-07: debits are fail-closed when the heartbeat is older than the freshness window (5 minutes).
 */
public class EligibilityPolicy {

    private static final Duration FRESHNESS_WINDOW = Duration.ofMinutes(5);

    /** Fail-closed: false when the member is not eligible, or the heartbeat is missing, stale or in the future. */
    public boolean canDebit(MemberEligibilitySnapshot snapshot, Instant lastHeartbeat, Instant now) {
        if (snapshot == null || !snapshot.canTransact() || lastHeartbeat == null || now == null) {
            return false;
        }
        Duration age = Duration.between(lastHeartbeat, now);
        return !age.isNegative() && age.compareTo(FRESHNESS_WINDOW) <= 0;
    }
}

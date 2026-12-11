package com.solidaria.savings.domain.service;

import com.solidaria.savings.domain.MemberEligibilitySnapshot;
import com.solidaria.savings.domain.RegulatoryParameterSet;
import java.time.Duration;
import java.time.Instant;

/**
 * Evaluates member eligibility for debits and deposits.
 *
 * <p>RN-02-07: Debits/withdrawals are fail-closed when heartbeat age exceeds
 * the freshness window (5 minutes). Deposits are always permitted.
 *
 * <p>RNF-DISP-03: Dispatch blocking based on eligibility.
 */
public class EligibilityPolicy {

    private static final Duration DEFAULT_FRESHNESS_WINDOW = Duration.ofMinutes(5);

    /**
     * Evaluates whether a debit is permitted.
     * Fail-closed: returns false when the member is not eligible or the
     * heartbeat is stale.
     *
     * @param snapshot   the member eligibility snapshot
     * @param lastHeartbeat the last eligibility heartbeat instant
     * @param now        the current instant
     * @param params     the regulatory parameter set (for freshness window)
     * @return true if the debit is permitted
     */
    public boolean canDebit(
            MemberEligibilitySnapshot snapshot, Instant lastHeartbeat, Instant now, RegulatoryParameterSet params) {
        if (snapshot == null || !snapshot.canTransact()) {
            return false;
        }

        Duration freshnessWindow = params != null ? params.eligibilityFreshnessWindow() : DEFAULT_FRESHNESS_WINDOW;

        if (lastHeartbeat == null || now == null) {
            return false;
        }

        Duration age = Duration.between(lastHeartbeat, now);
        return age.compareTo(freshnessWindow) <= 0 && !age.isNegative();
    }

    /**
     * Evaluates whether a deposit is permitted.
     * Deposits are always permitted regardless of eligibility or heartbeat.
     *
     * @return true (deposits are always permitted)
     */
    public boolean canDeposit() {
        return true;
    }
}

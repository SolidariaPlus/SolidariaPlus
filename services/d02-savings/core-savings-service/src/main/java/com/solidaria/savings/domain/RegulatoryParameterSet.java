package com.solidaria.savings.domain;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

/**
 * Immutable, versioned regulatory configuration for the savings bounded context.
 * Holds prudential limits and retention parameters used by domain services.
 *
 * <p>RES-02-01: Regulatory parameters are versioned and immutable.
 * ADR-066: Configuration values originate from approved regulatory sources.
 */
public record RegulatoryParameterSet(
        String version,

        /**
         * RESU threshold cap (N-04): maximum total deposits allowed.
         */
        MoneyCents resuThreshold,

        /**
         * Deposit cap percentage (N-03): 5% of total deposits.
         * Represented as BigDecimal for percentage comparison only, never for money.
         */
        BigDecimal depositCapPct,

        /**
         * Activation floor: total deposits below this value deactivate percentage cap.
         */
        MoneyCents depositCapFloor,

        /**
         * Minimum balance that must remain available on debits.
         */
        MoneyCents minBalance,

        /**
         * Data retention period in days (default 120).
         */
        int retentionDays,

        /**
         * Eligibility heartbeat freshness window (default 5 minutes).
         */
        Duration eligibilityFreshnessWindow) {

    /**
     * Default regulatory parameter set with standard values:
     * deposit cap 5%, floor 0, min balance 0, retention 120 days,
     * freshness window 5 minutes.
     *
     * @param version   the configuration version
     * @param threshold the RESU threshold cap
     */
    public RegulatoryParameterSet(String version, MoneyCents threshold) {
        this(version, threshold, new BigDecimal("5"), MoneyCents.of(0), MoneyCents.of(0), 120, Duration.ofMinutes(5));
    }

    /**
     * Checks whether the deposit cap is active (total deposits at or above floor).
     *
     * @param totalDeposits the current total deposits
     * @return true if the cap applies
     */
    public boolean isDepositCapActive(MoneyCents totalDeposits) {
        return totalDeposits.compareTo(new MoneyCents(0)) >= 0
                && (depositCapFloor.isZero()
                        || !totalDeposits.subtract(depositCapFloor).isNegative());
    }

    /**
     * Checks whether an eligibility heartbeat is still fresh.
     *
     * @param lastHeartbeat the last heartbeat instant
     * @param now           the current instant
     * @return true if the heartbeat age is within the freshness window
     */
    public boolean isEligibilityFresh(Instant lastHeartbeat, Instant now) {
        return Duration.between(lastHeartbeat, now).compareTo(eligibilityFreshnessWindow) <= 0;
    }
}

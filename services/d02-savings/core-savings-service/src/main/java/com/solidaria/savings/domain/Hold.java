package com.solidaria.savings.domain;

import java.time.Instant;

/**
 * A hold placed on account funds, either for disbursement or collateral purposes.
 * Holds reduce the available balance until released.
 */
public record Hold(
        String holdId, String accountId, HoldType type, MoneyCents amount, Instant expiresAt, boolean released) {

    /**
     * Creates a new unreleased hold.
     *
     * @param holdId the unique hold identifier
     * @param accountId the account the hold applies to
     * @param type the hold type
     * @param amount the held amount in minor units
     * @param expiresAt the hold expiration instant
     */
    public Hold(String holdId, String accountId, HoldType type, MoneyCents amount, Instant expiresAt) {
        this(holdId, accountId, type, amount, expiresAt, false);
    }

    /**
     * Returns a copy of this hold marked as released.
     *
     * @return a new Hold with released set to true
     */
    public Hold markAsReleased() {
        return new Hold(holdId, accountId, type, amount, expiresAt, true);
    }

    /**
     * Checks if this hold is active (not released and not expired).
     *
     * @param now the current instant
     * @return true if the hold is active
     */
    public boolean isActive(Instant now) {
        return !released && expiresAt.isAfter(now);
    }
}

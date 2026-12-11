package com.solidaria.savings.domain;

import java.math.BigInteger;
import java.time.Instant;

public final class Hold {

    private final String holdId;
    private final String accountId;
    private final BigInteger amountMinorUnits;
    private final Instant expiresAt;
    private final String reasonCode;

    public Hold(String holdId, String accountId, BigInteger amountMinorUnits, Instant expiresAt, String reasonCode) {
        this.holdId = holdId;
        this.accountId = accountId;
        this.amountMinorUnits = amountMinorUnits;
        this.expiresAt = expiresAt;
        this.reasonCode = reasonCode;
    }

    public String getHoldId() {
        return holdId;
    }

    public String getAccountId() {
        return accountId;
    }

    public BigInteger getAmountMinorUnits() {
        return amountMinorUnits;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public String getReasonCode() {
        return reasonCode;
    }
}

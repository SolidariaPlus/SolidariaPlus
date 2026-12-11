package com.solidaria.savings.domain;

import java.math.BigInteger;
import java.time.Instant;

public final class Account {

    private final String accountId;
    private final AccountStatus status;
    private final String currencyCode;
    private final Instant openedAt;
    private final BigInteger availableBalanceMinorUnits;
    private final BigInteger heldBalanceMinorUnits;

    public Account(
            String accountId,
            AccountStatus status,
            String currencyCode,
            Instant openedAt,
            BigInteger availableBalanceMinorUnits,
            BigInteger heldBalanceMinorUnits) {
        this.accountId = accountId;
        this.status = status;
        this.currencyCode = currencyCode;
        this.openedAt = openedAt;
        this.availableBalanceMinorUnits = availableBalanceMinorUnits;
        this.heldBalanceMinorUnits = heldBalanceMinorUnits;
    }

    public String getAccountId() {
        return accountId;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public Instant getOpenedAt() {
        return openedAt;
    }

    public BigInteger getAvailableBalanceMinorUnits() {
        return availableBalanceMinorUnits;
    }

    public BigInteger getHeldBalanceMinorUnits() {
        return heldBalanceMinorUnits;
    }
}

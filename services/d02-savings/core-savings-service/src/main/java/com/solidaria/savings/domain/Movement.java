package com.solidaria.savings.domain;

import java.math.BigInteger;
import java.time.Instant;

public final class Movement {

    private final String movementId;
    private final String accountId;
    private final MovementType type;
    private final BigInteger amountMinorUnits;
    private final String currencyCode;
    private final String descriptionCode;
    private final String idempotencyKey;
    private final Instant recordedAt;

    public Movement(
            String movementId,
            String accountId,
            MovementType type,
            BigInteger amountMinorUnits,
            String currencyCode,
            String descriptionCode,
            String idempotencyKey,
            Instant recordedAt) {
        this.movementId = movementId;
        this.accountId = accountId;
        this.type = type;
        this.amountMinorUnits = amountMinorUnits;
        this.currencyCode = currencyCode;
        this.descriptionCode = descriptionCode;
        this.idempotencyKey = idempotencyKey;
        this.recordedAt = recordedAt;
    }

    public String getMovementId() {
        return movementId;
    }

    public String getAccountId() {
        return accountId;
    }

    public MovementType getType() {
        return type;
    }

    public BigInteger getAmountMinorUnits() {
        return amountMinorUnits;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public String getDescriptionCode() {
        return descriptionCode;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }
}

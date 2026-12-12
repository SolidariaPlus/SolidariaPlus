package com.solidaria.savings.domain.event;

import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;

public record HoldPlacedEvent(
        String accountId,
        String memberId,
        String holdId,
        HoldType type,
        MoneyCents amount,
        Instant expiresAt,
        String reasonCode,
        String idempotencyKey,
        Instant placedAt)
        implements DomainEvent {

    @Override
    public String eventId() {
        return holdId;
    }

    @Override
    public String accountId() {
        return accountId;
    }

    @Override
    public String eventType() {
        return "HoldPlaced";
    }

    @Override
    public Instant occurredAt() {
        return placedAt;
    }

    @Override
    public String correlationId() {
        return idempotencyKey;
    }

    @Override
    public String payloadJson() {
        return "{\"accountId\":\"" + accountId + "\",\"memberId\":\"" + memberId + "\",\"holdId\":\"" + holdId
                + "\",\"holdType\":\"" + type + "\",\"amount_cents\":" + amount.cents()
                + ",\"currencyCode\":\"USD\",\"expires_at\":\"" + expiresAt + "\",\"reasonCode\":\"" + reasonCode
                + "\",\"idempotencyKey\":\"" + idempotencyKey + "\",\"placed_at\":\"" + placedAt + "\"}";
    }
}

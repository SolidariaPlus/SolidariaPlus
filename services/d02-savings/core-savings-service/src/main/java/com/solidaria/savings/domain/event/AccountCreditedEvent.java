package com.solidaria.savings.domain.event;

import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;

public record AccountCreditedEvent(
        String accountId,
        String memberId,
        MoneyCents amount,
        String currencyCode,
        String descriptionCode,
        String idempotencyKey,
        Instant recordedAt)
        implements DomainEvent {

    @Override
    public String eventId() {
        return idempotencyKey;
    }

    @Override
    public String accountId() {
        return accountId;
    }

    @Override
    public String eventType() {
        return "AccountCredited";
    }

    @Override
    public Instant occurredAt() {
        return recordedAt;
    }

    @Override
    public String correlationId() {
        return idempotencyKey;
    }

    @Override
    public String payloadJson() {
        return "{\"accountId\":\"" + accountId + "\",\"memberId\":\"" + memberId + "\",\"amount_cents\":"
                + amount.cents() + ",\"currencyCode\":\"" + currencyCode + "\",\"descriptionCode\":\"" + descriptionCode
                + "\",\"idempotencyKey\":\"" + idempotencyKey + "\",\"occurredAt\":\"" + recordedAt + "\"}";
    }
}

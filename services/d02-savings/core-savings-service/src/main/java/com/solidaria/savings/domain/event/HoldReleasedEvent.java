package com.solidaria.savings.domain.event;

import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;

public record HoldReleasedEvent(String accountId, String memberId, String holdId, MoneyCents amount, Instant releasedAt)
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
        return "HoldReleased";
    }

    @Override
    public Instant occurredAt() {
        return releasedAt;
    }

    @Override
    public String correlationId() {
        return accountId;
    }

    @Override
    public String payloadJson() {
        return "{\"accountId\":\"" + accountId + "\",\"memberId\":\"" + memberId + "\",\"holdId\":\"" + holdId
                + "\",\"amount_cents\":" + amount.cents() + ",\"currencyCode\":\"USD\",\"released_at\":\"" + releasedAt
                + "\"}";
    }
}

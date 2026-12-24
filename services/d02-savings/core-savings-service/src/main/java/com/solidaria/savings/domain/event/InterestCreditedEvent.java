package com.solidaria.savings.domain.event;

import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;

public record InterestCreditedEvent(
        String accountId, String memberId, MoneyCents interestAmount, String currencyCode, Instant creditedAt)
        implements DomainEvent {

    @Override
    public String eventId() {
        return accountId;
    }

    @Override
    public String accountId() {
        return accountId;
    }

    @Override
    public String eventType() {
        return "InterestCredited";
    }

    @Override
    public Instant occurredAt() {
        return creditedAt;
    }

    @Override
    public String correlationId() {
        return accountId;
    }

    @Override
    public String payloadJson() {
        return "{\"accountId\":\"" + accountId + "\",\"memberId\":\"" + memberId + "\",\"interest_cents\":"
                + interestAmount.cents() + ",\"currencyCode\":\"" + currencyCode + "\",\"credited_at\":\"" + creditedAt
                + "\"}";
    }
}

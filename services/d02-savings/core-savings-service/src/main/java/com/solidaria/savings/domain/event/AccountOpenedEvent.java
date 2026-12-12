package com.solidaria.savings.domain.event;

import com.solidaria.savings.domain.AccountStatus;
import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;

public record AccountOpenedEvent(
        String accountId,
        String memberId,
        MoneyCents openingBalance,
        String currencyCode,
        Instant openedAt,
        AccountStatus status)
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
        return "AccountOpened";
    }

    @Override
    public Instant occurredAt() {
        return openedAt;
    }

    @Override
    public String correlationId() {
        return accountId;
    }

    @Override
    public String payloadJson() {
        return "{\"accountId\":\"" + accountId + "\",\"memberId\":\"" + memberId + "\",\"opening_balance_cents\":"
                + openingBalance.cents() + ",\"currencyCode\":\"" + currencyCode + "\",\"openedAt\":\"" + openedAt
                + "\",\"status\":\"" + status + "\"}";
    }
}

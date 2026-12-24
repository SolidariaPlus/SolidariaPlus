package com.solidaria.savings.application;

import java.time.Instant;

/**
 * Outbox DTO for account opened events.
 */
public record AccountOpenedDto(String accountId, String memberId, String currencyCode, Instant openedAt)
        implements OutboxEvent {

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
}

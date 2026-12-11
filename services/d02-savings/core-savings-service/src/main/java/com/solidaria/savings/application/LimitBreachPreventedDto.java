package com.solidaria.savings.application;

import java.time.Instant;

/**
 * Outbox DTO for limit breach prevented events (N-03 / N-04).
 */
public record LimitBreachPreventedDto(
        String accountId, String memberId, String regulationCode, String message, Instant occurredAt)
        implements OutboxEvent {

    @Override
    public String eventType() {
        return "LimitBreachPrevented";
    }

    @Override
    public String correlationId() {
        return accountId;
    }
}

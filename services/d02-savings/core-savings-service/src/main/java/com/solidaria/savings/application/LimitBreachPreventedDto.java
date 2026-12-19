package com.solidaria.savings.application;

import java.time.Instant;

/** Outbox DTO: a credit was rejected because it would break N-03 or N-04. */
public record LimitBreachPreventedDto(
        String accountId,
        String limitCode,
        long attemptedBalanceCents,
        long limitCents,
        String idempotencyKey,
        Instant preventedAt)
        implements OutboxEvent {

    @Override
    public String eventType() {
        return "LimitBreachPrevented";
    }

    @Override
    public Instant occurredAt() {
        return preventedAt;
    }

    @Override
    public String correlationId() {
        return idempotencyKey;
    }
}

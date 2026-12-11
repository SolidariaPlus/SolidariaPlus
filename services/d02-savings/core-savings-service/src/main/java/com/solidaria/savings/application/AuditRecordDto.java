package com.solidaria.savings.application;

import java.time.Instant;

/**
 * Outbox DTO for audit record events.
 */
public record AuditRecordDto(
        String actorRef, String actionCode, String entityRef, Instant occurredAt, String correlationId)
        implements OutboxEvent {

    @Override
    public String eventType() {
        return "AuditRecord";
    }

    @Override
    public Instant occurredAt() {
        return occurredAt;
    }
}

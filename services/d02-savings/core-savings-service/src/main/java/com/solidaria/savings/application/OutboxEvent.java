package com.solidaria.savings.application;

import java.time.Instant;

/**
 * Marker interface for outbox events staged for reliable messaging.
 * Outbox events are DTOs managed by the use case layer, not domain events.
 */
public sealed interface OutboxEvent
        permits AccountOpenedDto, MovementRecordedDto, LimitBreachPreventedDto, AuditRecordDto {

    String eventType();

    Instant occurredAt();

    String correlationId();
}

package com.solidaria.savings.application;

import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;

/**
 * Outbox DTO for movement recorded events.
 */
public record MovementRecordedDto(
        String movementId,

        String accountId,

        String memberId,

        MoneyCents amount,

        String currencyCode,

        String descriptionCode,

        String idempotencyKey,

        Instant recordedAt)
        implements OutboxEvent {

    @Override
    public String eventType() {
        return "MovementRecorded";
    }

    @Override
    public Instant occurredAt() {
        return recordedAt;
    }

    @Override
    public String correlationId() {
        return movementId;
    }
}

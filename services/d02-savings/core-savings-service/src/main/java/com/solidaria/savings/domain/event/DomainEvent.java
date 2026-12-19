package com.solidaria.savings.domain.event;

import java.time.Instant;

/**
 * Marker interface for all domain events in the savings bounded context.
 * Events are immutable facts that represent something that happened.
 */
public sealed interface DomainEvent
        permits AccountOpenedEvent,
                AccountCreditedEvent,
                AccountDebitedEvent,
                HoldPlacedEvent,
                HoldReleasedEvent,
                InterestCreditedEvent {

    String eventId();

    String accountId();

    String eventType();

    Instant occurredAt();

    String correlationId();

    String payloadJson();
}

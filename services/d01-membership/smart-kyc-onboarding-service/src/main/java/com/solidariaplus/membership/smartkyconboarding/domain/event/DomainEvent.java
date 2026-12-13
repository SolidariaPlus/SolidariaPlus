package com.solidariaplus.membership.smartkyconboarding.domain.event;

import java.time.Instant;
import java.util.UUID;

/** Marker contract shared by immutable, PII-free domain events. */
public interface DomainEvent {
    UUID eventId();

    Instant occurredAt();
}

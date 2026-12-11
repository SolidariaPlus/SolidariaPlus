package com.solidariaplus.membership.smartkyconboarding.domain.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Base domain event. Framework-free.
 */
public record DomainEvent(UUID eventId, String topic, String eventKey, Instant occurredAt) {}

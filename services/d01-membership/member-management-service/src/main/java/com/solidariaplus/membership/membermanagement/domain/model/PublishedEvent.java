package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;
import java.util.UUID;

/** An event already delivered to Kafka. */
public record PublishedEvent(UUID eventId, Instant occurredAt) {}

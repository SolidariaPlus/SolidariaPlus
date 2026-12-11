package com.solidariaplus.membership.smartkyconboarding.application.command;

import java.time.Instant;
import java.util.UUID;

/** Mirrors the data and CloudEvent identity of SessionRevoked v1. */
public record RevokeSessionCommand(
        UUID eventId,
        String subject,
        UUID sessionId,
        String scope,
        String reason,
        Instant revokedAt,
        Instant tokensExpireBy) {}

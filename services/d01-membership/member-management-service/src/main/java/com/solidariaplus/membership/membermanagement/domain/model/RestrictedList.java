package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;
import java.util.UUID;

/** Metadata of a restricted list; the content stays in S3 (ADR-081). */
public record RestrictedList(
        UUID listId,
        String name,
        String description,
        String s3Key,
        Instant uploadedAt,
        Instant uploadExpiresAt,
        UUID uploadedBySub) {}

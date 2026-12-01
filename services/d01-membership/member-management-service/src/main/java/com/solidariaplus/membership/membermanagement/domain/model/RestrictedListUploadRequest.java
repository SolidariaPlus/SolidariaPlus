package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;
import java.util.UUID;

public record RestrictedListUploadRequest(String presignedUrl, UUID listId, Instant expiresAt) {}

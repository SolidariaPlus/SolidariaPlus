package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;
import java.util.UUID;

/** An uploaded list that is waiting for its content, being screened or in force. */
public record ScreeningList(UUID listId, String s3Key, RestrictedListStatus status, Instant uploadExpiresAt) {}

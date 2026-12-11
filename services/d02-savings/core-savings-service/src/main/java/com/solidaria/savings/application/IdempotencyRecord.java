package com.solidaria.savings.application;

import java.time.Instant;

/**
 * Immutable record stored in the idempotency store to detect duplicate requests.
 * Holds the full serialized response so a duplicate idempotency key returns
 * the same result without re-executing the command.
 *
 * <p>ADR-023: Idempotency key deduplication with 7-day retention window.
 */
public record IdempotencyRecord(
        String idempotencyKey,

        String memberId,

        String responseType,

        String serializedResponse,

        Instant createdAt,

        Instant expiresAt) {

    /**
     * Creates a new idempotency record with a 7-day expiry from creation.
     *
     * @param idempotencyKey the idempotency key
     * @param memberId       the member identifier
     * @param responseType   the type of response (e.g. MovementRecorded, AccountOpened)
     * @param serializedResponse the full serialized response payload
     * @param createdAt      the creation instant
     */
    public IdempotencyRecord(
            String idempotencyKey, String memberId, String responseType, String serializedResponse, Instant createdAt) {
        this(
                idempotencyKey,
                memberId,
                responseType,
                serializedResponse,
                createdAt,
                createdAt.plusSeconds(7L * 24 * 60 * 60));
    }

    /**
     * Checks whether this record has expired.
     *
     * @param now the current instant
     * @return true if the record is expired
     */
    public boolean isExpired(Instant now) {
        return now.isAfter(expiresAt);
    }
}

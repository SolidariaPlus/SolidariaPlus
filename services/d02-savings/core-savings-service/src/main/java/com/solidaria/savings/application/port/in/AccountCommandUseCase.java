package com.solidaria.savings.application.port.in;

import java.time.Instant;
import java.util.Optional;

/**
 * Account commands offered to the synchronous clients (gRPC, ADR-016). Every command carries an idempotency key; a
 * repeated key returns the first outcome. Business rejections surface as
 * {@link com.solidaria.savings.application.exception.SavingsApplicationException}.
 */
public interface AccountCommandUseCase {

    /**
     * Result of a command. {@code status} is the outcome ({@code CREDITED}, {@code DEBITED}, {@code HELD},
     * {@code RELEASED}) or {@code LIMIT_BREACH_PREVENTED} when a prudential limit stopped the movement; {@code id} is
     * the movement id, or the hold id for holds.
     */
    record CommandOutcome(
            String id, String accountId, String status, String message, long amountMinorUnits, Instant recordedAt) {

        public boolean limitBreachPrevented() {
            return "LIMIT_BREACH_PREVENTED".equals(status);
        }
    }

    /** A movement found by the idempotency key of the command that created it. */
    record MovementLookup(
            String movementId, String accountId, String status, long amountMinorUnits, Instant recordedAt) {}

    CommandOutcome creditAccount(
            String accountId,
            long amountMinorUnits,
            String currencyCode,
            String descriptionCode,
            String idempotencyKey,
            String actorRef);

    CommandOutcome debitAccount(
            String accountId,
            long amountMinorUnits,
            String currencyCode,
            String descriptionCode,
            String idempotencyKey,
            String actorRef);

    /**
     * {@code reasonCode} is {@code DISBURSEMENT} or {@code COLLATERAL}; a collateral hold may name its loan as
     * {@code COLLATERAL:<loan uuid>}, and that loan reference becomes the hold id. A null {@code expiresAt} means the
     * hold has no expiry.
     */
    CommandOutcome placeHold(
            String accountId,
            long amountMinorUnits,
            String currencyCode,
            Instant expiresAt,
            String reasonCode,
            String idempotencyKey,
            String actorRef);

    CommandOutcome releaseHold(String accountId, String holdId, String idempotencyKey, String actorRef);

    Optional<MovementLookup> getMovementByIdempotencyKey(String idempotencyKey);
}

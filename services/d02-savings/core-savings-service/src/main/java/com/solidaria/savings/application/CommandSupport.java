package com.solidaria.savings.application;

import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.exception.SavingsApplicationException.Kind;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.IdempotencyStorePort;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.DomainEvent;
import com.solidaria.savings.domain.exception.DomainException;
import com.solidaria.savings.domain.exception.HoldNotFoundException;
import com.solidaria.savings.domain.exception.InsufficientAvailableBalanceException;
import com.solidaria.savings.domain.exception.InvalidAccountStateException;
import com.solidaria.savings.domain.exception.NegativeBalanceException;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Steps every command use case shares: idempotent replay, aggregate loading and domain-error translation. */
public final class CommandSupport {

    private CommandSupport() {}

    /**
     * Returns the response stored for {@code key} while its 7-day window is open. A key that was first used for another
     * account or amount is a client bug and is rejected (ADR-023).
     */
    public static Optional<StoredResponse> replay(
            IdempotencyStorePort store, String key, String accountId, long amountCents, Instant now) {
        Optional<IdempotencyRecord> record = store.get(key);
        if (record.isEmpty() || record.get().isExpired(now)) {
            return Optional.empty();
        }
        Optional<StoredResponse> stored = StoredResponse.fromJson(record.get().serializedResponse());
        if (stored.isPresent()
                && ((stored.get().accountId() != null
                                && accountId != null
                                && !stored.get().accountId().equals(accountId))
                        || stored.get().amountCents() != amountCents)) {
            throw new SavingsApplicationException(
                    Kind.IDEMPOTENCY_KEY_REUSED, "Idempotency key " + key + " was used for a different request");
        }
        return Optional.of(stored.orElse(new StoredResponse(null, accountId, "REPLAYED", "", amountCents)));
    }

    /** Persists the response under the key of the request. */
    public static void remember(
            IdempotencyStorePort store,
            String key,
            String memberId,
            String responseType,
            StoredResponse response,
            Instant now) {
        store.save(key, new IdempotencyRecord(key, memberId, responseType, response.toJson(), now));
    }

    /** Replays the account's events; an account without events does not exist. */
    public static SavingsAccount load(
            AccountProjectionPort projection,
            AccountEventStorePort eventStore,
            EventReplayRebuilder replay,
            String accountId) {
        // Replaying costs more with every movement: only when the projection cannot be trusted
        Optional<SavingsAccount> current = projection.loadCurrent(accountId);
        if (current.isPresent()) {
            return current.get();
        }
        List<DomainEvent> events = eventStore.loadEvents(accountId);
        if (events.isEmpty()) {
            throw new SavingsApplicationException(Kind.ACCOUNT_NOT_FOUND, "Account not found: " + accountId);
        }
        return replay.rebuild(events);
    }

    /** Runs a domain operation and translates its business failures into application errors. */
    public static <T> T domain(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (InvalidAccountStateException e) {
            throw new SavingsApplicationException(Kind.ACCOUNT_CLOSED, e.getMessage(), e);
        } catch (InsufficientAvailableBalanceException | NegativeBalanceException e) {
            throw new SavingsApplicationException(Kind.INSUFFICIENT_FUNDS, e.getMessage(), e);
        } catch (HoldNotFoundException e) {
            throw new SavingsApplicationException(Kind.HOLD_NOT_FOUND, e.getMessage(), e);
        } catch (DomainException | IllegalArgumentException e) {
            throw new SavingsApplicationException(Kind.VALIDATION_FAILED, e.getMessage(), e);
        }
    }

    /** Stable movement id of a request: the same idempotency key always names the same movement. */
    public static String movementId(String idempotencyKey) {
        return UUID.nameUUIDFromBytes(("movement:" + idempotencyKey).getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .toString();
    }
}

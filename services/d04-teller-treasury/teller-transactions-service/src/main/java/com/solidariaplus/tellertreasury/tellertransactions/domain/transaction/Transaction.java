package com.solidariaplus.tellertreasury.tellertransactions.domain.transaction;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.VerificationCode;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** PENDING is the intent written before calling MS-03 (ADR-023). */
public final class Transaction {

    private final TransactionId id;
    private final UUID idempotencyKey;
    private final TransactionOrigin origin;
    private final TransactionItems items;
    private final TransactionId reverses;
    private final String authorizationNote;
    private TransactionStatus status = TransactionStatus.PENDING;
    private Folio folio;
    private VerificationCode verificationCode;
    private UUID movementId;
    private Instant completedAt;

    private Transaction(
            TransactionId id,
            UUID idempotencyKey,
            TransactionOrigin origin,
            TransactionItems items,
            TransactionId reverses,
            String authorizationNote) {
        this.id = id;
        this.idempotencyKey = idempotencyKey;
        this.origin = origin;
        this.items = items;
        this.reverses = reverses;
        this.authorizationNote = authorizationNote;
    }

    public static Transaction pending(
            TransactionId id,
            UUID idempotencyKey,
            TransactionOrigin origin,
            TransactionItems items,
            String authorizationNote) {
        return new Transaction(id, idempotencyKey, origin, items, null, authorizationNote);
    }

    /** Persisted outcome of a transaction. */
    public record Outcome(
            TransactionStatus status,
            Folio folio,
            VerificationCode verificationCode,
            UUID movementId,
            Instant completedAt) {}

    /** Rebuilds a stored transaction; {@code reverses} is null for an operation. */
    public static Transaction restore(
            TransactionId id,
            UUID idempotencyKey,
            TransactionOrigin origin,
            TransactionItems items,
            TransactionId reverses,
            String authorizationNote,
            Outcome outcome) {
        Transaction transaction = new Transaction(id, idempotencyKey, origin, items, reverses, authorizationNote);
        transaction.status = outcome.status();
        transaction.folio = outcome.folio();
        transaction.verificationCode = outcome.verificationCode();
        transaction.movementId = outcome.movementId();
        transaction.completedAt = outcome.completedAt();
        return transaction;
    }

    public static Transaction reversalOf(
            Transaction original,
            TransactionId id,
            UUID idempotencyKey,
            TransactionOrigin origin,
            Supplier<UUID> itemIds) {
        original.ensureReversible();
        return new Transaction(id, idempotencyKey, origin, original.items.reissued(itemIds), original.id, null);
    }

    public void recordMovement(UUID savingsMovement) {
        ensureUnsettled();
        movementId = savingsMovement;
    }

    public void complete(Folio assigned, VerificationCode code, Instant at) {
        ensureUnsettled();
        if (items.includes(Ledger.SAVINGS) && movementId == null) {
            throw DomainException.invalid("The savings movement is not recorded");
        }
        folio = assigned;
        verificationCode = code;
        completedAt = at;
        status = TransactionStatus.COMPLETED;
    }

    public void fail() {
        ensureUnsettled();
        status = TransactionStatus.FAILED;
    }

    public void markUnresolved() {
        ensureUnsettled();
        status = TransactionStatus.UNRESOLVED;
    }

    public void markReversed() {
        ensureReversible();
        status = TransactionStatus.REVERSED;
    }

    public void ensureReversible() {
        if (status != TransactionStatus.COMPLETED || kind() != TransactionKind.OPERATION) {
            throw conflict("Only a completed operation can be reversed");
        }
    }

    public void ensureSameRequest(MemberId member, TransactionItems requested) {
        if (!origin.memberId().equals(member) || !items.sameContentAs(requested)) {
            throw new DomainException(
                    DomainException.Code.IDEMPOTENCY_KEY_REUSED, "The key belongs to a different request");
        }
    }

    public boolean isSettled() {
        return status != TransactionStatus.PENDING && status != TransactionStatus.UNRESOLVED;
    }

    public boolean movedCash() {
        return status == TransactionStatus.COMPLETED || status == TransactionStatus.REVERSED;
    }

    public TransactionKind kind() {
        return reverses == null ? TransactionKind.OPERATION : TransactionKind.REVERSAL;
    }

    public Direction direction() {
        return reverses == null ? items.direction() : items.direction().opposite();
    }

    public MoneyCents total() {
        return items.total();
    }

    public TransactionId id() {
        return id;
    }

    public UUID idempotencyKey() {
        return idempotencyKey;
    }

    public TransactionOrigin origin() {
        return origin;
    }

    public TransactionItems items() {
        return items;
    }

    public TransactionStatus status() {
        return status;
    }

    public Optional<TransactionId> reverses() {
        return Optional.ofNullable(reverses);
    }

    public Optional<String> authorizationNote() {
        return Optional.ofNullable(authorizationNote);
    }

    public Optional<Folio> folio() {
        return Optional.ofNullable(folio);
    }

    public Optional<VerificationCode> verificationCode() {
        return Optional.ofNullable(verificationCode);
    }

    public Optional<UUID> movementId() {
        return Optional.ofNullable(movementId);
    }

    public Optional<Instant> completedAt() {
        return Optional.ofNullable(completedAt);
    }

    private void ensureUnsettled() {
        if (isSettled()) {
            throw conflict("The transaction is already settled");
        }
    }

    private static DomainException conflict(String message) {
        return new DomainException(DomainException.Code.CONCURRENT_MODIFICATION, message);
    }
}

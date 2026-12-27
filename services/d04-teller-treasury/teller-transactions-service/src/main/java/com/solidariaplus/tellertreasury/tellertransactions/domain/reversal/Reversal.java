package com.solidariaplus.tellertreasury.tellertransactions.domain.reversal;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Reversal saga with second authorization (RF-08-10 to RF-08-12). */
public final class Reversal {

    private final ReversalId id;
    private final TransactionId transactionId;
    private final String reason;
    private final Subject requester;
    private final Instant requestedAt;
    /** Each step waits for one result per affected item. */
    private final Map<CompensationStep, Map<UUID, StepStatus>> steps;

    private ReversalStatus status = ReversalStatus.REQUESTED;
    private Subject authorizer;
    private Instant authorizedAt;
    private Instant completedAt;

    private Reversal(
            ReversalId id,
            TransactionId transactionId,
            String reason,
            Subject requester,
            Instant requestedAt,
            Map<CompensationStep, Map<UUID, StepStatus>> steps) {
        this.id = id;
        this.transactionId = transactionId;
        this.reason = reason;
        this.requester = requester;
        this.requestedAt = requestedAt;
        this.steps = steps;
    }

    public static Reversal request(
            ReversalId id, Transaction original, String reason, Subject requester, ReversalPolicy policy, Instant now) {
        if (reason == null || reason.isBlank()) {
            throw DomainException.invalid("A reason is required");
        }
        policy.ensureEligible(original, now);
        Map<CompensationStep, Map<UUID, StepStatus>> steps = new EnumMap<>(CompensationStep.class);
        original.items()
                .items()
                .forEach(item -> steps.computeIfAbsent(
                                CompensationStep.of(item.purpose().ledger()), step -> new LinkedHashMap<>())
                        .put(item.itemId(), StepStatus.PENDING));
        return new Reversal(id, original.id(), reason, requester, now, steps);
    }

    /** Persisted progress of a reversal; {@code itemSteps} holds the result of each reversed item. */
    public record Progress(
            ReversalStatus status,
            Subject authorizer,
            Instant authorizedAt,
            Instant completedAt,
            Map<CompensationStep, Map<UUID, StepStatus>> itemSteps) {}

    public static Reversal restore(
            ReversalId id,
            TransactionId transactionId,
            String reason,
            Subject requester,
            Instant requestedAt,
            Progress progress) {
        Reversal reversal = new Reversal(id, transactionId, reason, requester, requestedAt, copy(progress.itemSteps()));
        reversal.status = progress.status();
        reversal.authorizer = progress.authorizer();
        reversal.authorizedAt = progress.authorizedAt();
        reversal.completedAt = progress.completedAt();
        return reversal;
    }

    public void authorize(Subject actor, Instant at) {
        ensureStatus(ReversalStatus.REQUESTED);
        if (requester.equals(actor)) {
            throw new DomainException(DomainException.Code.SAME_PERSON_NOT_ALLOWED, "The requester cannot authorize");
        }
        authorizer = actor;
        authorizedAt = at;
        status = ReversalStatus.AUTHORIZED;
    }

    public void start() {
        ensureStatus(ReversalStatus.AUTHORIZED);
        status = ReversalStatus.IN_PROGRESS;
    }

    /** Replies may be repeated or arrive after a failure; FAILED is never overwritten. */
    public void completeStep(CompensationStep step, UUID itemId, Instant at) {
        record(step, itemId, StepStatus.DONE);
        if (status == ReversalStatus.IN_PROGRESS && steps().values().stream().allMatch(StepStatus.DONE::equals)) {
            status = ReversalStatus.COMPLETED;
            completedAt = at;
        }
    }

    public void failStep(CompensationStep step, UUID itemId) {
        record(step, itemId, StepStatus.FAILED);
        status = ReversalStatus.FAILED;
    }

    public boolean awaits(CompensationStep step) {
        return steps().get(step) == StepStatus.PENDING;
    }

    public ReversalId id() {
        return id;
    }

    public TransactionId transactionId() {
        return transactionId;
    }

    public String reason() {
        return reason;
    }

    public Subject requester() {
        return requester;
    }

    public Instant requestedAt() {
        return requestedAt;
    }

    public ReversalStatus status() {
        return status;
    }

    public Map<CompensationStep, StepStatus> steps() {
        Map<CompensationStep, StepStatus> summary = new EnumMap<>(CompensationStep.class);
        steps.forEach((step, results) -> summary.put(step, summarize(results.values())));
        return Collections.unmodifiableMap(summary);
    }

    public Map<CompensationStep, Map<UUID, StepStatus>> itemSteps() {
        return Collections.unmodifiableMap(copy(steps));
    }

    public Optional<CompensationStep> failedStep() {
        return steps().entrySet().stream()
                .filter(step -> step.getValue() == StepStatus.FAILED)
                .map(Map.Entry::getKey)
                .findFirst();
    }

    public Optional<Subject> authorizer() {
        return Optional.ofNullable(authorizer);
    }

    public Optional<Instant> authorizedAt() {
        return Optional.ofNullable(authorizedAt);
    }

    public Optional<Instant> completedAt() {
        return Optional.ofNullable(completedAt);
    }

    private void record(CompensationStep step, UUID itemId, StepStatus result) {
        boolean running = status == ReversalStatus.IN_PROGRESS || status == ReversalStatus.FAILED;
        boolean repeated = status == ReversalStatus.COMPLETED && result == StepStatus.DONE;
        boolean expected = steps.containsKey(step) && steps.get(step).containsKey(itemId);
        if (!expected || !(running || repeated)) {
            throw conflict("The reply does not apply to this reversal");
        }
        steps.get(step).put(itemId, result);
    }

    private static Map<CompensationStep, Map<UUID, StepStatus>> copy(
            Map<CompensationStep, Map<UUID, StepStatus>> source) {
        Map<CompensationStep, Map<UUID, StepStatus>> target = new EnumMap<>(CompensationStep.class);
        source.forEach((step, items) -> target.put(step, new LinkedHashMap<>(items)));
        return target;
    }

    private static StepStatus summarize(Collection<StepStatus> results) {
        if (results.contains(StepStatus.FAILED)) {
            return StepStatus.FAILED;
        }
        return results.contains(StepStatus.PENDING) ? StepStatus.PENDING : StepStatus.DONE;
    }

    private void ensureStatus(ReversalStatus expected) {
        if (status != expected) {
            throw conflict("The reversal is " + status);
        }
    }

    private static DomainException conflict(String message) {
        return new DomainException(DomainException.Code.CONCURRENT_MODIFICATION, message);
    }
}

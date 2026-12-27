package com.solidariaplus.tellertreasury.tellertransactions.domain.reversal;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/** Reversal saga with second authorization (RF-08-10 to RF-08-12). */
public final class Reversal {

    private final ReversalId id;
    private final TransactionId transactionId;
    private final String reason;
    private final Subject requester;
    private final Instant requestedAt;
    private final Map<CompensationStep, StepStatus> steps;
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
            Map<CompensationStep, StepStatus> steps) {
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
        Map<CompensationStep, StepStatus> steps = new EnumMap<>(CompensationStep.class);
        Arrays.stream(CompensationStep.values())
                .filter(step -> original.items().includes(step.ledger()))
                .forEach(step -> steps.put(step, StepStatus.PENDING));
        return new Reversal(id, original.id(), reason, requester, now, steps);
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
    public void completeStep(CompensationStep step, Instant at) {
        record(step, StepStatus.DONE);
        if (status == ReversalStatus.IN_PROGRESS && steps.values().stream().allMatch(StepStatus.DONE::equals)) {
            status = ReversalStatus.COMPLETED;
            completedAt = at;
        }
    }

    public void failStep(CompensationStep step) {
        record(step, StepStatus.FAILED);
        status = ReversalStatus.FAILED;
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
        return Collections.unmodifiableMap(steps);
    }

    public Optional<CompensationStep> failedStep() {
        return steps.entrySet().stream()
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

    private void record(CompensationStep step, StepStatus result) {
        boolean running = status == ReversalStatus.IN_PROGRESS || status == ReversalStatus.FAILED;
        boolean repeated = status == ReversalStatus.COMPLETED && result == StepStatus.DONE;
        if (!steps.containsKey(step) || !(running || repeated)) {
            throw conflict("The reply does not apply to this reversal");
        }
        steps.put(step, result);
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

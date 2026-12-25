package com.solidariaplus.savings.interestandcontributions.domain.run;

import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import java.time.Instant;
import java.util.UUID;

/**
 * A scheduled run; {@code (type, key)} is its natural key. {@code checkpoint} is the last account or member completed,
 * where an interrupted run resumes (RF-04-14).
 */
public record Run(
        UUID runId,
        RunType type,
        String key,
        RunStatus status,
        UUID checkpoint,
        long processed,
        long failed,
        Instant startedAt,
        Instant finishedAt) {

    public static Run start(UUID runId, RunType type, String key, Instant now) {
        return new Run(runId, type, key, RunStatus.RUNNING, null, 0, 0, now, null);
    }

    public boolean isCompleted() {
        return status == RunStatus.COMPLETED;
    }

    public Run advance(UUID lastCompleted, long count) {
        requireNotCompleted();
        return new Run(runId, type, key, RunStatus.RUNNING, lastCompleted, processed + count, failed, startedAt, null);
    }

    public Run fail(Instant now) {
        requireNotCompleted();
        return new Run(runId, type, key, RunStatus.FAILED, checkpoint, processed, failed + 1, startedAt, now);
    }

    public Run complete(Instant now) {
        requireNotCompleted();
        return new Run(runId, type, key, RunStatus.COMPLETED, checkpoint, processed, failed, startedAt, now);
    }

    private void requireNotCompleted() {
        if (isCompleted()) {
            throw new DomainException(DomainException.Code.VALIDATION_FAILED, "A completed run does not change");
        }
    }
}

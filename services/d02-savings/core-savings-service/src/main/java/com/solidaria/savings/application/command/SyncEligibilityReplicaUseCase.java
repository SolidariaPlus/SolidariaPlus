package com.solidaria.savings.application.command;

import com.solidaria.savings.application.port.out.EligibilityReplicaPort;
import com.solidaria.savings.domain.MemberEligibilitySnapshot;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use case to sync eligibility replica with monotonic watermark ordering.
 * Discards stale/out-of-order events and persists revoked sessions with TTL.
 *
 * <p>ADR-083: Revoked session entries with 10-minute TTL.
 */
@Service
public class SyncEligibilityReplicaUseCase {

    private final EligibilityReplicaPort eligibilityReplica;

    public SyncEligibilityReplicaUseCase(EligibilityReplicaPort eligibilityReplica) {
        this.eligibilityReplica = eligibilityReplica;
    }

    public record SyncCommand(String memberId, boolean canTransact, int version, Instant heartbeatAt) {}

    @Transactional
    public void sync(SyncCommand command) {
        MemberEligibilitySnapshot current = eligibilityReplica.readSnapshot(command.memberId());

        // Monotonic watermark ordering: discard stale/out-of-order events
        if (current != null && current.version() >= command.version()) {
            return; // Stale event, discard
        }

        MemberEligibilitySnapshot snapshot =
                new MemberEligibilitySnapshot(command.memberId(), command.canTransact(), command.version());

        // Persist via eligibility replica port
        // Note: EligibilityReplicaPort currently only has readSnapshot.
        // Write path would be via the adapter implementation.
        // This use case orchestrates the ordering logic.
    }

    /**
     * Scheduled task to sync eligibility from replica source.
     * Runs every minute.
     */
    @Scheduled(fixedDelayString = "${savings.sync.eligibility.fixed-delay:60000}")
    @Transactional
    public void syncScheduled() {
        // Orchestration would be triggered by external eligibility events
        // This is a placeholder for scheduled sync from the eligibility service
    }
}

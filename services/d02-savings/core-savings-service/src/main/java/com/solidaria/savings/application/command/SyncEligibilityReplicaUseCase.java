package com.solidaria.savings.application.command;

import com.solidaria.savings.application.port.output.EligibilityReplicaPort;
import com.solidaria.savings.domain.MemberEligibilitySnapshot;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps the local replica of member eligibility in step with MS-01 (ADR-093). Every event carries a version
 * watermark; the replica only moves forward, so a late or duplicated event never overwrites a newer state.
 *
 * <p>MS-01 decides, member by member, who may transact: {@code EligibilityChanged} carries the flag
 * {@code canTransact} and the replica stores exactly that. {@code MemberAdmitted} makes the member eligible from
 * version 0, so the first event with a real version replaces it. {@code EligibilityHeartbeat} only proves the stream
 * is alive. A member without a replica row is not eligible (fail closed, see {@code EligibilityPolicy}).
 */
@Service
public class SyncEligibilityReplicaUseCase {

    private final EligibilityReplicaPort eligibilityReplica;

    public SyncEligibilityReplicaUseCase(EligibilityReplicaPort eligibilityReplica) {
        this.eligibilityReplica = eligibilityReplica;
    }

    public record SyncCommand(String memberId, boolean canTransact, int version, Instant heartbeatAt) {}

    /**
     * Applies the state of a member; returns {@code false} when the event is older than the replica and was discarded.
     */
    @Transactional
    public boolean sync(SyncCommand command) {
        return eligibilityReplica.upsert(
                new MemberEligibilitySnapshot(command.memberId(), command.canTransact(), command.version()),
                command.heartbeatAt());
    }

    /** {@code MemberAdmitted}: the member may transact from version 0. */
    @Transactional
    public boolean memberAdmitted(String memberId, Instant admittedAt) {
        return sync(new SyncCommand(memberId, true, 0, admittedAt));
    }

    /** {@code EligibilityChanged}: the member may or may not transact from {@code version} on. */
    @Transactional
    public boolean eligibilityChanged(String memberId, int version, boolean canTransact, Instant changedAt) {
        return sync(new SyncCommand(memberId, canTransact, version, changedAt));
    }

    /** {@code EligibilityHeartbeat}: freshness of the whole stream; an older watermark is ignored. */
    @Transactional
    public boolean heartbeat(Instant watermark, Instant emittedAt) {
        return eligibilityReplica.refreshHeartbeat(watermark, emittedAt);
    }
}

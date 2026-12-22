package com.solidaria.savings.application.port.output;

import com.solidaria.savings.domain.MemberEligibilitySnapshot;
import java.time.Instant;
import java.util.Optional;

public interface EligibilityReplicaPort {

    /** @return the replica of the member, or null if MS-01 has not sent it yet */
    MemberEligibilitySnapshot readSnapshot(String memberId);

    /** Instant of the last EligibilityHeartbeat or EligibilityChanged applied for the member (ADR-002). */
    Optional<Instant> lastHeartbeat(String memberId);

    /** Records a heartbeat of the eligibility stream; one older than the stored watermark is ignored. */
    boolean refreshHeartbeat(Instant watermark, Instant emittedAt);

    /**
     * Applies a snapshot only if its version is not older than the stored one (monotonic watermark).
     *
     * @return true if the replica changed
     */
    boolean upsert(MemberEligibilitySnapshot snapshot, Instant heartbeatAt);
}

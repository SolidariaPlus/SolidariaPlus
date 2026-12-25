package com.solidariaplus.savings.interestandcontributions.application.port.output;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Members copied from the events of MS-01. */
public interface MemberReplicaPort {

    boolean exists(UUID memberId);

    /** Ignores an event older than the stored one. */
    void save(UUID memberId, boolean active, Instant occurredAt);

    /** Active members after {@code afterMemberId} (null for the first), ordered by id. */
    List<UUID> activeMembers(UUID afterMemberId, int size);
}

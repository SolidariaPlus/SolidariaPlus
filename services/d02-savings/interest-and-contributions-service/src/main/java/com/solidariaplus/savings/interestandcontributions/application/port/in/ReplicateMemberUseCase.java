package com.solidariaplus.savings.interestandcontributions.application.port.in;

import java.time.Instant;
import java.util.UUID;

/** Keeps the copy of the members of MS-01 used to issue dues. */
public interface ReplicateMemberUseCase {

    void replicate(String eventId, UUID memberId, boolean active, Instant occurredAt);
}

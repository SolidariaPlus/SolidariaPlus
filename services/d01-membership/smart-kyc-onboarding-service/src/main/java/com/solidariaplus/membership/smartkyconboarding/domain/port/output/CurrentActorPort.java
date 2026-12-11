package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Output port to resolve the current authenticated actor (sub + role).
 */
public interface CurrentActorPort {

    Optional<String> actorSub();

    Optional<String> actorRole();

    default boolean hasValidSupervisionGrant(String actorSub, String grantId, UUID memberId, Instant at) {
        return false;
    }

    default boolean hasValidSupervisionGrant(String actorSub, String grantId, Instant at) {
        return false;
    }
}

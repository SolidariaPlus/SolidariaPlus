package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import java.util.Optional;

/**
 * Output port to resolve the current authenticated actor (sub + role).
 */
public interface CurrentActorPort {

    Optional<String> actorSub();

    Optional<String> actorRole();
}

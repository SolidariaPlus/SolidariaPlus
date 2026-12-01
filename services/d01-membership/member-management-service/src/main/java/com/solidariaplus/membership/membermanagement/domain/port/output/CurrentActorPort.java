package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.Actor;

public interface CurrentActorPort {
    /** The authenticated caller, or the service itself when no person started the action. */
    Actor current();
}

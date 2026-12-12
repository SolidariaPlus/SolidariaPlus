package com.solidariaplus.membership.membermanagement.infrastructure.simulation;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Stops a production start that asks for simulated decisions. */
@Component
@Profile("prod")
public class SimulationProductionGuard {

    public SimulationProductionGuard(@Value("${" + BondCertificationSimulator.ENABLED + ":false}") boolean enabled) {
        if (enabled) {
            throw new IllegalStateException(BondCertificationSimulator.ENABLED + " must not be enabled in production");
        }
    }
}

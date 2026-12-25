package com.solidariaplus.savings.interestandcontributions.application.port.output;

import com.solidariaplus.savings.interestandcontributions.domain.arrears.ArrearsStatus;
import java.util.Optional;
import java.util.UUID;

/** Arrears flag of each member. */
public interface ArrearsStatusPort {

    Optional<ArrearsStatus> find(UUID memberId);

    void save(ArrearsStatus status);
}

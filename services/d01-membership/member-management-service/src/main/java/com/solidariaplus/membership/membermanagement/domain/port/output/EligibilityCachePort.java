package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import java.util.Optional;
import java.util.UUID;

public interface EligibilityCachePort {
    /** Stores the value unless the cache already holds the same or a newer version. */
    void put(UUID memberId, Eligibility eligibility);

    Optional<Eligibility> get(UUID memberId);
}

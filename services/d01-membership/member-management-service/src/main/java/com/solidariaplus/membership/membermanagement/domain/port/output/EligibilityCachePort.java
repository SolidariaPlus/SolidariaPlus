package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import java.util.Optional;
import java.util.UUID;

public interface EligibilityCachePort {
    void put(UUID memberId, Eligibility eligibility);

    Optional<Eligibility> get(UUID memberId);

    void evict(UUID memberId);
}

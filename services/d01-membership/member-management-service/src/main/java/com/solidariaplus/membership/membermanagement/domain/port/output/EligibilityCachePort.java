package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.util.Optional;

public interface EligibilityCachePort {
    void put(MemberId memberId, Eligibility eligibility);

    Optional<Eligibility> get(MemberId memberId);

    void evict(MemberId memberId);
}

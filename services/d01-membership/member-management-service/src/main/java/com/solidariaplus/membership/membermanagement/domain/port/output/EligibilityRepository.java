package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.util.Optional;

public interface EligibilityRepository {
    void save(Eligibility eligibility);

    Optional<Eligibility> findByMemberId(MemberId memberId);

    void deleteByMemberId(MemberId memberId);
}

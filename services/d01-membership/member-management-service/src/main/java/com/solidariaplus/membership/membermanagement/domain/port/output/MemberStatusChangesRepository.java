package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatusChange;
import java.util.List;

public interface MemberStatusChangesRepository {
    void saveAll(List<MemberStatusChange> statusChanges);

    List<MemberStatusChange> findByMemberId(MemberId memberId);
}

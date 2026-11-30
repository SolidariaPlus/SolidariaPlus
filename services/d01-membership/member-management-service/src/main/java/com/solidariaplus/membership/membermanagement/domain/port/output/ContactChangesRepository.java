package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.ContactChange;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.util.List;

public interface ContactChangesRepository {
    void saveAll(List<ContactChange> contactChanges);

    List<ContactChange> findByMemberId(MemberId memberId);
}

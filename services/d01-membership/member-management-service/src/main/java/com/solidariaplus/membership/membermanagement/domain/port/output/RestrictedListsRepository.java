package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.RestrictedList;

public interface RestrictedListsRepository {
    void save(RestrictedList restrictedList);
}

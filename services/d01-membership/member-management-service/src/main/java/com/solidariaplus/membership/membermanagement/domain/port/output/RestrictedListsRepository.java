package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.RestrictedList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RestrictedListsRepository {
    RestrictedList save(RestrictedList restrictedList);

    Optional<RestrictedList> findById(UUID listId);

    List<RestrictedList> findAll();
}

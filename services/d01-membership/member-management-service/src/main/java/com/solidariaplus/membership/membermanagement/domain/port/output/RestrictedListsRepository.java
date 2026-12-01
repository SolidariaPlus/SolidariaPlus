package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.RestrictedList;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedListStatus;
import com.solidariaplus.membership.membermanagement.domain.model.ScreeningList;
import java.util.List;
import java.util.UUID;

public interface RestrictedListsRepository {
    void save(RestrictedList restrictedList);

    /** Lists with any of the given statuses, oldest first. */
    List<ScreeningList> findByStatus(RestrictedListStatus... statuses);

    /** {@code detail} is a reason code or {@code null}. */
    void updateStatus(UUID listId, RestrictedListStatus status, String detail, int entries);
}

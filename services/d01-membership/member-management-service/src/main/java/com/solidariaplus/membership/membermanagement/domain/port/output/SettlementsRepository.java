package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.Settlement;
import java.util.Optional;
import java.util.UUID;

public interface SettlementsRepository {
    void insert(Settlement settlement);

    /** Locks the settlement until the transaction ends. */
    Optional<Settlement> findForUpdate(UUID settlementId);

    void updateAuthorization(Settlement settlement);
}

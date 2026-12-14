package com.solidaria.savings.application.port.output;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.domain.SavingsAccount;
import java.util.Optional;

public interface AccountProjectionPort {

    void saveProjection(SavingsAccount account);

    /**
     * Takes the row lock of the account (SELECT ... FOR UPDATE, ADR-008). Concurrent writers of the same
     * account queue here until the transaction ends. Must run inside a transaction.
     *
     * @return false if the account has no projection yet
     */
    boolean lockForUpdate(String accountId);

    Optional<AccountProjectionView> findByAccountId(String accountId);

    Optional<AccountProjectionView> findByMemberId(String memberId);

    /** Accounts ordered by id, strictly after {@code afterAccountId} (null for the first page). */
    java.util.List<AccountProjectionView> findPage(String afterAccountId, int limit);
}

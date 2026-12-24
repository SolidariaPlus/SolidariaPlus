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

    /** The account with its holds, or empty if the projection is missing or behind the event stream. */
    Optional<SavingsAccount> loadCurrent(String accountId);

    Optional<AccountProjectionView> findByAccountId(String accountId);

    Optional<AccountProjectionView> findByMemberId(String memberId);

    /** Sum of every balance, to compare with the total deposits control (RNF-03-05). */
    long sumBalanceCents();

    /** Accounts ordered by id, strictly after {@code afterAccountId} (null for the first page). */
    java.util.List<AccountProjectionView> findPage(String afterAccountId, int limit);
}

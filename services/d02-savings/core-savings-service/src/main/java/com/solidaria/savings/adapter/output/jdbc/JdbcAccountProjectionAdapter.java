package com.solidaria.savings.adapter.output.jdbc;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.domain.AccountStatus;
import com.solidaria.savings.domain.Hold;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.SavingsAccount;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** CQRS projection on {@code savings_accounts}. Writers take the row lock first (ADR-008). */
@Repository
public class JdbcAccountProjectionAdapter implements AccountProjectionPort {

    private static final String COLUMNS =
            "account_id, member_id, balance_cents, held_cents, available_cents, status, version, opened_at, updated_at";

    private final JdbcClient jdbc;

    public JdbcAccountProjectionAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void saveProjection(SavingsAccount account) {
        jdbc.sql("""
                        INSERT INTO savings_accounts (
                            account_id, member_id, balance_cents, held_cents, available_cents,
                            status, version, updated_at)
                        VALUES (:accountId, :memberId, :balance, :held, :available, :status, :version, NOW())
                        ON CONFLICT (account_id) DO UPDATE SET
                            balance_cents = EXCLUDED.balance_cents,
                            held_cents = EXCLUDED.held_cents,
                            available_cents = EXCLUDED.available_cents,
                            status = EXCLUDED.status,
                            version = EXCLUDED.version,
                            updated_at = EXCLUDED.updated_at
                        """)
                .param("accountId", UUID.fromString(account.getAccountId()))
                .param("memberId", UUID.fromString(account.getMemberId()))
                .param("balance", account.getBalanceCents().cents())
                .param("held", account.getHeldCents().cents())
                .param("available", account.getAvailableCents().cents())
                .param("status", account.getStatus().name())
                .param("version", account.getVersion())
                .update();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean lockForUpdate(String accountId) {
        return jdbc.sql("SELECT account_id FROM savings_accounts WHERE account_id = :id FOR UPDATE")
                .param("id", UUID.fromString(accountId))
                .query(UUID.class)
                .optional()
                .isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SavingsAccount> loadCurrent(String accountId) {
        UUID id = UUID.fromString(accountId);
        // The version is the number of events applied: MAX uses the unique index of the stream
        return jdbc.sql("""
                        SELECT member_id, balance_cents, held_cents, status, version
                        FROM savings_accounts a
                        WHERE account_id = :id AND version = (
                            SELECT MAX(sequence_number) FROM savings_account_events e
                            WHERE e.account_id = a.account_id)
                        """)
                .param("id", id)
                .query((rs, row) -> SavingsAccount.restore(
                        accountId,
                        rs.getString("member_id"),
                        MoneyCents.of(rs.getLong("balance_cents")),
                        MoneyCents.of(rs.getLong("held_cents")),
                        AccountStatus.valueOf(rs.getString("status")),
                        rs.getInt("version"),
                        holdsOf(id)))
                .optional();
    }

    private List<Hold> holdsOf(UUID accountId) {
        return jdbc.sql("""
                        SELECT hold_id, account_id, hold_type, amount_cents, expires_at, status
                        FROM account_holds WHERE account_id = :id ORDER BY created_at
                        """)
                .param("id", accountId)
                .query(JdbcHoldAdapter::toHold)
                .list();
    }

    @Override
    @Transactional(readOnly = true)
    public long sumBalanceCents() {
        return jdbc.sql("SELECT COALESCE(SUM(balance_cents), 0) FROM savings_accounts")
                .query(Long.class)
                .single();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AccountProjectionView> findByAccountId(String accountId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM savings_accounts WHERE account_id = :id")
                .param("id", UUID.fromString(accountId))
                .query(JdbcAccountProjectionAdapter::toView)
                .optional();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AccountProjectionView> findByMemberId(String memberId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM savings_accounts WHERE member_id = :id")
                .param("id", UUID.fromString(memberId))
                .query(JdbcAccountProjectionAdapter::toView)
                .optional();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AccountProjectionView> findPage(String afterAccountId, int limit) {
        if (afterAccountId == null) {
            return jdbc.sql("SELECT " + COLUMNS + " FROM savings_accounts ORDER BY account_id LIMIT :limit")
                    .param("limit", limit)
                    .query(JdbcAccountProjectionAdapter::toView)
                    .list();
        }
        return jdbc.sql("SELECT " + COLUMNS
                        + " FROM savings_accounts WHERE account_id > :after ORDER BY account_id LIMIT :limit")
                .param("after", UUID.fromString(afterAccountId))
                .param("limit", limit)
                .query(JdbcAccountProjectionAdapter::toView)
                .list();
    }

    private static AccountProjectionView toView(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new AccountProjectionView(
                rs.getString("account_id"),
                rs.getString("member_id"),
                rs.getLong("balance_cents"),
                rs.getLong("held_cents"),
                rs.getLong("available_cents"),
                rs.getString("status"),
                rs.getInt("version"),
                rs.getObject("opened_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant());
    }
}

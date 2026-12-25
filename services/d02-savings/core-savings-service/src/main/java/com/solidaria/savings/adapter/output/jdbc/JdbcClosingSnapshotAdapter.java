package com.solidaria.savings.adapter.output.jdbc;

import com.solidaria.savings.application.ClosingSnapshotView;
import com.solidaria.savings.application.MemberClosingSnapshotView;
import com.solidaria.savings.application.port.output.ClosingSnapshotPort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Daily closing balances on {@code closing_balance_snapshots}; the first snapshot of an account and date wins. */
@Repository
public class JdbcClosingSnapshotAdapter implements ClosingSnapshotPort {

    private static final String COLUMNS =
            "account_id, business_date, balance_cents, held_cents, currency_code, closed_at";

    private final JdbcClient jdbc;

    public JdbcClosingSnapshotAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public boolean save(ClosingSnapshotView snapshot) {
        return jdbc.sql("""
                                INSERT INTO closing_balance_snapshots (
                                    account_id, business_date, balance_cents, held_cents, currency_code, closed_at)
                                VALUES (:accountId, :businessDate, :balance, :held, :currency, :closedAt)
                                ON CONFLICT (account_id, business_date) DO NOTHING
                                """)
                        .param("accountId", UUID.fromString(snapshot.accountId()))
                        .param("businessDate", snapshot.businessDate())
                        .param("balance", snapshot.balanceCents())
                        .param("held", snapshot.heldCents())
                        .param("currency", snapshot.currencyCode())
                        .param("closedAt", OffsetDateTime.ofInstant(snapshot.closedAt(), ZoneOffset.UTC))
                        .update()
                > 0;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClosingSnapshotView> find(String accountId, LocalDate from, LocalDate to, LocalDate after, int limit) {
        return jdbc.sql("SELECT " + COLUMNS + """

                        FROM closing_balance_snapshots
                        WHERE account_id = :accountId
                          AND business_date >= :from AND business_date <= :to
                          AND (CAST(:after AS DATE) IS NULL OR business_date > CAST(:after AS DATE))
                        ORDER BY business_date
                        LIMIT :limit
                        """)
                .param("accountId", UUID.fromString(accountId))
                .param("from", from)
                .param("to", to)
                .param("after", after)
                .param("limit", limit)
                .query(JdbcClosingSnapshotAdapter::toView)
                .list();
    }

    @Override
    @Transactional(readOnly = true)
    public List<MemberClosingSnapshotView> findByDate(LocalDate date, String afterAccountId, int limit) {
        return jdbc.sql("""
                        SELECT s.account_id, s.business_date, s.balance_cents, s.held_cents, s.currency_code,
                               s.closed_at, a.member_id
                        FROM closing_balance_snapshots s
                        JOIN savings_accounts a ON a.account_id = s.account_id
                        WHERE s.business_date = :date
                          AND (CAST(:after AS UUID) IS NULL OR s.account_id > CAST(:after AS UUID))
                        ORDER BY s.account_id
                        LIMIT :limit
                        """)
                .param("date", date)
                .param("after", afterAccountId)
                .param("limit", limit)
                .query((rs, row) -> new MemberClosingSnapshotView(rs.getString("member_id"), toView(rs, row)))
                .list();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasMissing(LocalDate date, Instant openedUntil) {
        return jdbc.sql("""
                        SELECT EXISTS (
                            SELECT 1 FROM savings_accounts a
                            WHERE a.opened_at <= :openedUntil
                              AND NOT EXISTS (
                                  SELECT 1 FROM closing_balance_snapshots s
                                  WHERE s.account_id = a.account_id AND s.business_date = :date))
                        """)
                .param("openedUntil", OffsetDateTime.ofInstant(openedUntil, ZoneOffset.UTC))
                .param("date", date)
                .query(Boolean.class)
                .single();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ClosingSnapshotView> findLatestOnOrBefore(String accountId, LocalDate date) {
        return jdbc.sql("SELECT " + COLUMNS + """

                        FROM closing_balance_snapshots
                        WHERE account_id = :accountId AND business_date <= :date
                        ORDER BY business_date DESC
                        LIMIT 1
                        """)
                .param("accountId", UUID.fromString(accountId))
                .param("date", date)
                .query(JdbcClosingSnapshotAdapter::toView)
                .optional();
    }

    private static ClosingSnapshotView toView(ResultSet rs, int row) throws SQLException {
        return new ClosingSnapshotView(
                rs.getString("account_id"),
                rs.getObject("business_date", LocalDate.class),
                rs.getLong("balance_cents"),
                rs.getLong("held_cents"),
                rs.getString("currency_code"),
                rs.getObject("closed_at", OffsetDateTime.class).toInstant());
    }
}

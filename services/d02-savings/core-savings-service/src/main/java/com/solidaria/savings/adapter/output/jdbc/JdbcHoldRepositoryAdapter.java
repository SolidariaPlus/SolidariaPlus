package com.solidaria.savings.adapter.output.jdbc;

import com.solidaria.savings.application.port.output.HoldRepository;
import com.solidaria.savings.domain.Hold;
import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MoneyCents;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Active and released holds on {@code account_holds}. A release is stored once; its instant is kept. */
@Repository
public class JdbcHoldRepositoryAdapter implements HoldRepository {

    private final JdbcClient jdbc;

    public JdbcHoldRepositoryAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Hold> findById(String holdId) {
        return jdbc.sql("""
                        SELECT hold_id, account_id, hold_type, amount_cents, expires_at, status
                        FROM account_holds WHERE hold_id = :id
                        """)
                .param("id", UUID.fromString(holdId))
                .query((rs, row) -> {
                    OffsetDateTime expires = rs.getObject("expires_at", OffsetDateTime.class);
                    return new Hold(
                            rs.getString("hold_id"),
                            rs.getString("account_id"),
                            HoldType.valueOf(rs.getString("hold_type")),
                            MoneyCents.of(rs.getLong("amount_cents")),
                            expires == null ? null : expires.toInstant(),
                            "RELEASED".equals(rs.getString("status")));
                })
                .optional();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Hold> findActiveCollateralByLoan(String loanRef) {
        return jdbc.sql("""
                        SELECT hold_id, account_id, hold_type, amount_cents, expires_at, status
                        FROM account_holds
                        WHERE loan_id = :loan AND hold_type = 'COLLATERAL' AND status = 'ACTIVE'
                        """)
                .param("loan", UUID.fromString(loanRef))
                .query((rs, row) -> {
                    OffsetDateTime expires = rs.getObject("expires_at", OffsetDateTime.class);
                    return new Hold(
                            rs.getString("hold_id"),
                            rs.getString("account_id"),
                            HoldType.valueOf(rs.getString("hold_type")),
                            MoneyCents.of(rs.getLong("amount_cents")),
                            expires == null ? null : expires.toInstant());
                })
                .optional();
    }

    @Override
    @Transactional
    public void save(Hold hold) {
        // The id of a collateral hold is the reference of the loan it guarantees
        jdbc.sql("""
                        INSERT INTO account_holds (
                            hold_id, account_id, hold_type, loan_id, amount_cents, status, expires_at, created_at,
                            released_at)
                        VALUES (:id, :accountId, :type, CASE WHEN :type = 'COLLATERAL' THEN :id END, :amount,
                                :status, :expiresAt, NOW(), CASE WHEN :status = 'RELEASED' THEN NOW() END)
                        ON CONFLICT (hold_id) DO UPDATE SET
                            status = EXCLUDED.status,
                            released_at = COALESCE(account_holds.released_at, EXCLUDED.released_at)
                        """)
                .param("id", UUID.fromString(hold.holdId()))
                .param("accountId", UUID.fromString(hold.accountId()))
                .param("type", hold.type().name())
                .param("amount", hold.amount().cents())
                .param("status", hold.released() ? "RELEASED" : "ACTIVE")
                .param(
                        "expiresAt",
                        hold.expiresAt() == null ? null : OffsetDateTime.ofInstant(hold.expiresAt(), ZoneOffset.UTC))
                .update();
    }

    @Override
    @Transactional
    public void delete(String holdId) {
        jdbc.sql("DELETE FROM account_holds WHERE hold_id = :id")
                .param("id", UUID.fromString(holdId))
                .update();
    }
}

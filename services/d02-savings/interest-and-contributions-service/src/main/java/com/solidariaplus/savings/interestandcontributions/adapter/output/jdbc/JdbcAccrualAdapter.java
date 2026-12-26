package com.solidariaplus.savings.interestandcontributions.adapter.output.jdbc;

import com.solidariaplus.savings.interestandcontributions.adapter.config.PersistenceAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.output.AccrualPort;
import com.solidariaplus.savings.interestandcontributions.domain.interest.DailyAccrual;
import java.sql.Types;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@PersistenceAdapter
public class JdbcAccrualAdapter implements AccrualPort {

    private final JdbcClient jdbc;

    public JdbcAccrualAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean saveIfAbsent(UUID runId, DailyAccrual accrual) {
        return jdbc.sql("""
                                INSERT INTO daily_accruals
                                    (account_id, accrual_date, run_id, closing_balance_cents, accrued_cents)
                                VALUES (:account, :date, :run, :balance, :accrued)
                                ON CONFLICT (account_id, accrual_date) DO NOTHING
                                """)
                        .param("account", accrual.accountId())
                        .param("date", accrual.accrualDate())
                        .param("run", runId)
                        .param("balance", accrual.closingBalance().cents())
                        .param("accrued", accrual.accruedCents())
                        .update()
                == 1;
    }

    @Override
    public List<AccountTotal> monthlyTotals(YearMonth month, UUID afterAccountId, int size) {
        return jdbc.sql("""
                        SELECT account_id, SUM(accrued_cents) AS accrued FROM daily_accruals
                        WHERE accrual_date BETWEEN :from AND :to
                          AND (CAST(:after AS uuid) IS NULL OR account_id > CAST(:after AS uuid))
                        GROUP BY account_id ORDER BY account_id LIMIT :size
                        """)
                .param("from", month.atDay(1))
                .param("to", month.atEndOfMonth())
                .param("after", afterAccountId == null ? null : afterAccountId.toString(), Types.VARCHAR)
                .param("size", size)
                .query((row, index) ->
                        new AccountTotal(row.getObject("account_id", UUID.class), row.getBigDecimal("accrued")))
                .list();
    }

    @Override
    public Total totalOfDate(LocalDate date) {
        return total(date, date);
    }

    @Override
    public Total totalOfMonth(YearMonth month) {
        return total(month.atDay(1), month.atEndOfMonth());
    }

    private Total total(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT COALESCE(SUM(accrued_cents), 0) AS accrued, COUNT(DISTINCT account_id) AS accounts
                        FROM daily_accruals WHERE accrual_date BETWEEN :from AND :to
                        """)
                .param("from", from)
                .param("to", to)
                .query((row, index) -> new Total(row.getBigDecimal("accrued"), row.getInt("accounts")))
                .single();
    }
}

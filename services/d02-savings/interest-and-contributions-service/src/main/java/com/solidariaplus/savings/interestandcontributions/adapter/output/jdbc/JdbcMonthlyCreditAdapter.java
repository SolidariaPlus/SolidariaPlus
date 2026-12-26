package com.solidariaplus.savings.interestandcontributions.adapter.output.jdbc;

import com.solidariaplus.savings.interestandcontributions.adapter.config.PersistenceAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.output.MonthlyCreditPort;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.interest.MonthlyCredit;
import java.time.YearMonth;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@PersistenceAdapter
public class JdbcMonthlyCreditAdapter implements MonthlyCreditPort {

    private final JdbcClient jdbc;

    public JdbcMonthlyCreditAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean saveIfAbsent(UUID runId, MonthlyCredit credit) {
        return jdbc.sql("""
                                INSERT INTO monthly_credits
                                    (account_id, period_month, command_id, run_id, amount_cents)
                                VALUES (:account, :month, :command, :run, :amount)
                                ON CONFLICT (account_id, period_month) DO NOTHING
                                """)
                        .param("account", credit.accountId())
                        .param("month", credit.periodMonth().toString())
                        .param("command", credit.commandId())
                        .param("run", runId)
                        .param("amount", credit.amount().cents())
                        .update()
                == 1;
    }

    @Override
    public MoneyCents totalOfMonth(YearMonth month) {
        return MoneyCents.of(
                jdbc.sql("SELECT COALESCE(SUM(amount_cents), 0) FROM monthly_credits WHERE period_month = :month")
                        .param("month", month.toString())
                        .query(Long.class)
                        .single());
    }
}

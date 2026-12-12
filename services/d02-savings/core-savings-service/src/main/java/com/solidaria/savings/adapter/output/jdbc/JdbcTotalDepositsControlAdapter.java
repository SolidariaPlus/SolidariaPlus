package com.solidaria.savings.adapter.output.jdbc;

import com.solidaria.savings.application.port.output.TotalDepositsControlPort;
import com.solidaria.savings.domain.MoneyCents;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Single-row control ledger {@code total_deposits_control} (id = 1). The N-03 cap check and the update of the
 * total run under the same row lock (ADR-010).
 */
@Repository
public class JdbcTotalDepositsControlAdapter implements TotalDepositsControlPort {

    private final JdbcClient jdbc;

    public JdbcTotalDepositsControlAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public MoneyCents readTotalDepositsCents(String memberId) {
        long total = jdbc.sql("SELECT total_cents FROM total_deposits_control WHERE id = 1 FOR UPDATE")
                .query(Long.class)
                .single();
        return MoneyCents.of(total);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void adjustTotal(String memberId, MoneyCents delta) {
        jdbc.sql("""
                        UPDATE total_deposits_control
                        SET total_cents = total_cents + :delta, updated_at = NOW()
                        WHERE id = 1
                        """).param("delta", delta.cents()).update();
    }

    @Override
    @Transactional(readOnly = true)
    public MoneyCents currentTotal() {
        return MoneyCents.of(jdbc.sql("SELECT total_cents FROM total_deposits_control WHERE id = 1")
                .query(Long.class)
                .single());
    }
}

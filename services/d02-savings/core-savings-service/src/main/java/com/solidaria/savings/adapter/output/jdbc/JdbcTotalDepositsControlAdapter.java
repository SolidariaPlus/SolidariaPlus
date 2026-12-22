package com.solidaria.savings.adapter.output.jdbc;

import com.solidaria.savings.application.port.output.TotalDepositsControlPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Single-row ledger {@code total_deposits_control} (id = 1). Credits lock it to enforce N-03 (ADR-010). */
@Repository
public class JdbcTotalDepositsControlAdapter implements TotalDepositsControlPort {

    private final JdbcClient jdbc;

    public JdbcTotalDepositsControlAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public long lockAndGetTotalCents() {
        return jdbc.sql("SELECT total_cents FROM total_deposits_control WHERE id = 1 FOR UPDATE")
                .query(Long.class)
                .single();
    }

    @Override
    @Transactional(readOnly = true)
    public long totalCents() {
        return jdbc.sql("SELECT total_cents FROM total_deposits_control WHERE id = 1")
                .query(Long.class)
                .single();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void add(long deltaCents) {
        jdbc.sql("""
                        UPDATE total_deposits_control
                        SET total_cents = total_cents + :delta, updated_at = NOW()
                        WHERE id = 1
                        """).param("delta", deltaCents).update();
    }
}

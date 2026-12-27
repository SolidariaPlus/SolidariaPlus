package com.solidariaplus.tellertreasury.tellertransactions.adapter.output.persistence;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.OutboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.FolioPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The counter row stays locked until the transaction ends, so a rollback returns the folio and no gap is left
 * (ADR-007). A database sequence would not give it back.
 */
@Repository
@OutboundAdapter
public class JdbcFolioAdapter implements FolioPort {

    private final JdbcClient jdbc;

    public JdbcFolioAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Folio next(int financialYear) {
        long sequence =
                jdbc.sql("""
                        INSERT INTO folio_counters AS counter (financial_year, next_value) VALUES (:year, 2)
                        ON CONFLICT (financial_year) DO UPDATE SET next_value = counter.next_value + 1
                        RETURNING next_value - 1
                        """).param("year", financialYear).query(Long.class).single();
        return new Folio(financialYear, sequence);
    }
}

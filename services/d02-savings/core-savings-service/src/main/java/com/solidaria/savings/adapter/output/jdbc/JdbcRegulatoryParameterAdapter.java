package com.solidaria.savings.adapter.output.jdbc;

import com.solidaria.savings.application.port.output.RegulatoryParameterPort;
import com.solidaria.savings.domain.RegulatoryParameterSet;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Reads the newest row of {@code regulatory_parameters}; a new version is a new row. */
@Repository
public class JdbcRegulatoryParameterAdapter implements RegulatoryParameterPort {

    private final JdbcClient jdbc;

    public JdbcRegulatoryParameterAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public RegulatoryParameterSet current() {
        return jdbc.sql("""
                        SELECT version, resu_threshold_cents, deposit_cap_percent,
                               deposit_cap_floor_cents, min_balance_cents
                        FROM regulatory_parameters
                        ORDER BY version DESC
                        LIMIT 1
                        """)
                .query((rs, row) -> new RegulatoryParameterSet(
                        rs.getInt("version"),
                        rs.getLong("resu_threshold_cents"),
                        rs.getInt("deposit_cap_percent"),
                        rs.getLong("deposit_cap_floor_cents"),
                        rs.getLong("min_balance_cents")))
                .single();
    }
}

package com.solidaria.savings.adapter.output.jdbc;

import com.solidaria.savings.application.port.output.RegulatoryParameterPort;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.RegulatoryParameterSet;
import java.time.Duration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Reads the versioned regulatory parameters (N-03 cap, N-04 RESU threshold) from the single row. */
@Repository
public class JdbcRegulatoryParameterAdapter implements RegulatoryParameterPort {

    private final JdbcClient jdbc;

    public JdbcRegulatoryParameterAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public RegulatoryParameterSet readCurrentParameters() {
        return jdbc.sql("""
                        SELECT version, resu_threshold_cents, deposit_cap_pct, deposit_cap_floor_cents,
                               min_balance_cents, retention_days, eligibility_freshness_window_minutes
                        FROM regulatory_parameters WHERE id = 1
                        """)
                .query((rs, row) -> new RegulatoryParameterSet(
                        rs.getString("version"),
                        MoneyCents.of(rs.getLong("resu_threshold_cents")),
                        rs.getBigDecimal("deposit_cap_pct"),
                        MoneyCents.of(rs.getLong("deposit_cap_floor_cents")),
                        MoneyCents.of(rs.getLong("min_balance_cents")),
                        rs.getInt("retention_days"),
                        Duration.ofMinutes(rs.getInt("eligibility_freshness_window_minutes"))))
                .single();
    }
}

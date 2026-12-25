package com.solidariaplus.savings.interestandcontributions.adapter.output.jdbc;

import com.solidariaplus.savings.interestandcontributions.adapter.config.PersistenceAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.output.InterestRatePort;
import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestRate;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@PersistenceAdapter
public class JdbcInterestRateAdapter implements InterestRatePort {

    private final JdbcClient jdbc;

    public JdbcInterestRateAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(InterestRate rate) {
        jdbc.sql("""
                        INSERT INTO interest_rates (product_code, effective_from, annual_rate, set_at)
                        VALUES (:product, :from, :rate, :setAt)
                        ON CONFLICT (product_code, effective_from)
                        DO UPDATE SET annual_rate = EXCLUDED.annual_rate, set_at = EXCLUDED.set_at
                        """)
                .param("product", rate.productCode())
                .param("from", rate.effectiveFrom())
                .param("rate", rate.annualRate())
                .param("setAt", SqlTypes.timestamp(rate.setAt()))
                .update();
    }

    @Override
    public List<InterestRate> findByProduct(String productCode) {
        return jdbc.sql("SELECT * FROM interest_rates WHERE product_code = :product ORDER BY effective_from")
                .param("product", productCode)
                .query(JdbcInterestRateAdapter::rate)
                .list();
    }

    @Override
    public List<InterestRate> findAll() {
        return jdbc.sql("SELECT * FROM interest_rates ORDER BY product_code, effective_from")
                .query(JdbcInterestRateAdapter::rate)
                .list();
    }

    private static InterestRate rate(ResultSet row, int index) throws SQLException {
        return new InterestRate(
                row.getString("product_code"),
                row.getBigDecimal("annual_rate"),
                row.getObject("effective_from", LocalDate.class),
                SqlTypes.instant(row, "set_at"));
    }
}

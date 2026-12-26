package com.solidariaplus.savings.interestandcontributions.adapter.output.jdbc;

import com.solidariaplus.savings.interestandcontributions.adapter.config.PersistenceAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.output.ArrearsStatusPort;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.arrears.ArrearsStatus;
import java.sql.Types;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@PersistenceAdapter
public class JdbcArrearsStatusAdapter implements ArrearsStatusPort {

    private final JdbcClient jdbc;

    public JdbcArrearsStatusAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ArrearsStatus> find(UUID memberId) {
        return jdbc.sql("SELECT * FROM arrears_status WHERE member_id = :member")
                .param("member", memberId)
                .query((row, index) -> new ArrearsStatus(
                        memberId,
                        row.getInt("overdue_dues_count"),
                        MoneyCents.of(row.getLong("overdue_cents")),
                        row.getObject("since", LocalDate.class)))
                .optional();
    }

    @Override
    public void save(ArrearsStatus status) {
        jdbc.sql("""
                        INSERT INTO arrears_status (member_id, overdue_dues_count, overdue_cents, since)
                        VALUES (:member, :count, :cents, :since)
                        ON CONFLICT (member_id) DO UPDATE SET
                            overdue_dues_count = EXCLUDED.overdue_dues_count,
                            overdue_cents = EXCLUDED.overdue_cents, since = EXCLUDED.since
                        """)
                .param("member", status.memberId())
                .param("count", status.overdueDuesCount())
                .param("cents", status.overdueAmount().cents())
                .param("since", status.since(), Types.DATE)
                .update();
    }
}

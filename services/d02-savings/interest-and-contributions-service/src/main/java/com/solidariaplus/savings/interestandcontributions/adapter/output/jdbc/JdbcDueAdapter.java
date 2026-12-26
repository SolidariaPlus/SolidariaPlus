package com.solidariaplus.savings.interestandcontributions.adapter.output.jdbc;

import com.solidariaplus.savings.interestandcontributions.adapter.config.PersistenceAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.output.DuePort;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import com.solidariaplus.savings.interestandcontributions.domain.dues.DueType;
import com.solidariaplus.savings.interestandcontributions.domain.dues.MinutesReference;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@PersistenceAdapter
public class JdbcDueAdapter implements DuePort {

    private final JdbcClient jdbc;

    public JdbcDueAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean saveIfAbsent(UUID runId, Due due) {
        MinutesReference minutes = due.minutes();
        return jdbc.sql("""
                                INSERT INTO dues (due_id, member_id, due_type, period, due_date, amount_cents,
                                                  outstanding_cents, minutes_number, minutes_date, run_id)
                                VALUES (:id, :member, :type, :period, :dueDate, :amount, :outstanding,
                                        :minutesNumber, :minutesDate, :run)
                                ON CONFLICT (member_id, due_type, period) DO NOTHING
                                """)
                        .param("id", due.dueId())
                        .param("member", due.memberId())
                        .param("type", due.type().name())
                        .param("period", due.period())
                        .param("dueDate", due.dueDate())
                        .param("amount", due.amount().cents())
                        .param("outstanding", due.outstanding().cents())
                        .param("minutesNumber", minutes == null ? null : minutes.number(), Types.VARCHAR)
                        .param("minutesDate", minutes == null ? null : minutes.date(), Types.DATE)
                        .param("run", runId)
                        .update()
                == 1;
    }

    @Override
    public List<Due> findByMemberForUpdate(UUID memberId) {
        return jdbc.sql("SELECT * FROM dues WHERE member_id = :member ORDER BY due_date, period, due_id FOR UPDATE")
                .param("member", memberId)
                .query(JdbcDueAdapter::due)
                .list();
    }

    @Override
    public List<Due> findOutstanding(UUID memberId) {
        return jdbc.sql("""
                        SELECT * FROM dues WHERE member_id = :member AND outstanding_cents > 0
                        ORDER BY due_date, period, due_id
                        """)
                .param("member", memberId)
                .query(JdbcDueAdapter::due)
                .list();
    }

    @Override
    public void updateOutstanding(Due due) {
        jdbc.sql("UPDATE dues SET outstanding_cents = :outstanding WHERE due_id = :id")
                .param("outstanding", due.outstanding().cents())
                .param("id", due.dueId())
                .update();
    }

    @Override
    public List<UUID> membersWithUnpaidDuesBefore(LocalDate date, UUID afterMemberId, int size) {
        return jdbc.sql("""
                        SELECT DISTINCT member_id FROM dues
                        WHERE outstanding_cents > 0 AND due_date < :date
                          AND (CAST(:after AS uuid) IS NULL OR member_id > CAST(:after AS uuid))
                        ORDER BY member_id LIMIT :size
                        """)
                .param("date", date)
                .param("after", afterMemberId == null ? null : afterMemberId.toString(), Types.VARCHAR)
                .param("size", size)
                .query(UUID.class)
                .list();
    }

    private static Due due(ResultSet row, int index) throws SQLException {
        String minutes = row.getString("minutes_number");
        return new Due(
                row.getObject("due_id", UUID.class),
                row.getObject("member_id", UUID.class),
                DueType.valueOf(row.getString("due_type")),
                row.getString("period"),
                row.getObject("due_date", LocalDate.class),
                MoneyCents.of(row.getLong("amount_cents")),
                MoneyCents.of(row.getLong("outstanding_cents")),
                minutes == null ? null : new MinutesReference(minutes, row.getObject("minutes_date", LocalDate.class)));
    }
}

package com.solidariaplus.tellertreasury.tellertransactions.adapter.output.persistence;

import static com.solidariaplus.tellertreasury.tellertransactions.adapter.output.persistence.SqlTypes.instant;
import static com.solidariaplus.tellertreasury.tellertransactions.adapter.output.persistence.SqlTypes.timestamp;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.OutboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SessionReplicaPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@OutboundAdapter
public class JdbcSessionReplicaAdapter implements SessionReplicaPort {

    private static final String SELECT = """
            SELECT session_id, teller_sub, station_id, opening_cash_cents, business_date, opened_at, closed_at
            FROM session_replica
            """;

    private final JdbcClient jdbc;

    public JdbcSessionReplicaAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(TillSession session) {
        jdbc.sql("""
                        INSERT INTO session_replica (session_id, teller_sub, station_id, opening_cash_cents,
                            business_date, status, opened_at, closed_at)
                        VALUES (:id, :teller, :station, :cash, :date, :status, :openedAt, :closedAt)
                        ON CONFLICT (session_id) DO UPDATE SET status = EXCLUDED.status,
                            closed_at = EXCLUDED.closed_at
                        """)
                .param("id", session.id().value())
                .param("teller", session.teller().value())
                .param("station", session.stationId())
                .param("cash", session.openingCash().value())
                .param("date", session.businessDate())
                .param("status", session.isOpen() ? "OPEN" : "CLOSED")
                .param("openedAt", timestamp(session.openedAt()))
                .param("closedAt", timestamp(session.closedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
    }

    @Override
    public Optional<TillSession> findById(SessionId id) {
        return jdbc.sql(SELECT + "WHERE session_id = :id")
                .param("id", id.value())
                .query(JdbcSessionReplicaAdapter::session)
                .optional();
    }

    @Override
    public Optional<TillSession> findOpenByTeller(Subject teller) {
        return openByTeller(teller, "");
    }

    @Override
    public Optional<TillSession> lockOpenByTeller(Subject teller) {
        return openByTeller(teller, " FOR UPDATE");
    }

    private Optional<TillSession> openByTeller(Subject teller, String lock) {
        return jdbc.sql(SELECT + "WHERE teller_sub = :teller AND status = 'OPEN' ORDER BY opened_at DESC LIMIT 1"
                        + lock)
                .param("teller", teller.value())
                .query(JdbcSessionReplicaAdapter::session)
                .optional();
    }

    private static TillSession session(ResultSet row, int index) throws SQLException {
        return new TillSession(
                new SessionId(row.getObject("session_id", UUID.class)),
                new Subject(row.getString("teller_sub")),
                row.getString("station_id"),
                new MoneyCents(row.getLong("opening_cash_cents")),
                row.getObject("business_date", LocalDate.class),
                instant(row, "opened_at"),
                instant(row, "closed_at"));
    }
}

package com.solidariaplus.tellertreasury.vaultreconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The rules that the database enforces by itself. */
@Tag("integration")
class SchemaIntegrationTest {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.6-alpine");

    @BeforeAll
    static void migrate() {
        POSTGRES.start();
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration", "classpath:db/seed")
                .load()
                .migrate();
    }

    @AfterAll
    static void stop() {
        POSTGRES.stop();
    }

    @Test
    void seedsOneVaultThatMatchesItsHistory() throws SQLException {
        try (Connection connection = connect();
                Statement statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT v.balance_cents, sum(m.change_cents),"
                        + " count(DISTINCT v.vault_id) FROM vaults v JOIN vault_movements m USING (vault_id)"
                        + " GROUP BY v.balance_cents")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getLong(1)).isEqualTo(279_562);
            assertThat(rows.getLong(2)).isEqualTo(279_562);
            assertThat(rows.getLong(3)).isEqualTo(1);
        }
    }

    @Test
    void rejectsASecondOpenSessionOfATeller() throws SQLException {
        execute(openSession("teller-a", null));

        assertThatThrownBy(() -> execute(openSession("teller-a", null))).hasMessageContaining("till_sessions_ix1");
    }

    @Test
    void rejectsReusingAnOpeningAuthorization() throws SQLException {
        UUID authorization = UUID.randomUUID();
        execute("INSERT INTO opening_authorizations (authorization_id, teller_sub, reason, authorized_by_sub)"
                + " VALUES ('" + authorization + "', 'teller-b', 'pending', 'board')");
        execute(openSession("teller-b", authorization));
        execute("UPDATE till_sessions SET status = 'RECONCILED' WHERE teller_sub = 'teller-b'");

        assertThatThrownBy(() -> execute(openSession("teller-b", authorization)))
                .hasMessageContaining("till_sessions_ix3");
    }

    @Test
    void rejectsChangingTheVaultHistory() {
        assertThatThrownBy(() -> execute("UPDATE vault_movements SET change_cents = 0"))
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> execute("DELETE FROM vault_movements")).hasMessageContaining("append-only");
        assertThatThrownBy(() -> execute("TRUNCATE device_events")).hasMessageContaining("append-only");
    }

    @Test
    void rejectsAnAdjustmentAuthorizedByItsRequester() {
        String insert = "INSERT INTO vault_adjustments (adjustment_id, direction, amount_cents, reason,"
                + " requested_by_sub, authorized_by_sub, status, business_date, authorized_at) VALUES ('"
                + UUID.randomUUID()
                + "', 'IN', 100, 'recount', 'teller-a', 'teller-a', 'AUTHORIZED', current_date, now())";

        assertThatThrownBy(() -> execute(insert)).hasMessageContaining("vault_adjustments_dual_control");
    }

    private static String openSession(String teller, UUID authorization) {
        return "INSERT INTO till_sessions (session_id, teller_sub, station_id, status, business_date,"
                + " opening_cash_cents, expected_cash_cents, opening_authorization_id) VALUES ('" + UUID.randomUUID()
                + "', '" + teller + "', 'ST-01', 'OPEN', current_date, 100, 100, "
                + (authorization == null ? "NULL" : "'" + authorization + "'") + ")";
    }

    private static void execute(String sql) throws SQLException {
        try (Connection connection = connect();
                Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}

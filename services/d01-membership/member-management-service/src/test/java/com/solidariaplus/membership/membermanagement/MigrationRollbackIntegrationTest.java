package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Every migration has a rollback script, and applying, rolling back and applying again works. */
@Tag("integration")
@Testcontainers
class MigrationRollbackIntegrationTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.6-alpine");

    @Test
    void appliesRollsBackAndAppliesAgain() throws Exception {
        Flyway flyway = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load();
        int applied = flyway.migrate().migrationsExecuted;
        List<Resource> rollbacks = rollbacksNewestFirst();
        assertThat(rollbacks).hasSize(applied);

        try (Connection connection =
                DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())) {
            rollbacks.forEach(script -> ScriptUtils.executeSqlScript(connection, script));

            assertThat(count(
                            connection,
                            "SELECT count(*) FROM information_schema.tables "
                                    + "WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history'"))
                    .isZero();
            try (Statement statement = connection.createStatement()) {
                statement.execute("DROP TABLE flyway_schema_history");
            }
        }

        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(applied);
    }

    private static List<Resource> rollbacksNewestFirst() throws Exception {
        Resource[] scripts = new PathMatchingResourcePatternResolver().getResources("classpath:db/rollback/U*.sql");
        return Arrays.stream(scripts)
                .sorted(Comparator.comparingInt(MigrationRollbackIntegrationTest::version)
                        .reversed())
                .toList();
    }

    private static int version(Resource script) {
        String name = script.getFilename();
        return Integer.parseInt(name.substring(1, name.indexOf("__")));
    }

    private static long count(Connection connection, String query) throws SQLException {
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(query)) {
            result.next();
            return result.getLong(1);
        }
    }
}

package com.solidaria.savings.support;

import com.solidaria.savings.adapter.config.DomainServicesConfig;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

/**
 * Real PostgreSQL (Testcontainers) with the Flyway migrations applied, and a small Spring context with the real
 * adapters and use cases. Each test class gets its own database, so tests never share rows or locks.
 */
public final class SavingsTestContext implements AutoCloseable {

    // Every test class has its own pool and database, so the default of 100 connections is not enough
    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:17-alpine").withCommand("postgres", "-c", "max_connections=600");

    static {
        POSTGRES.start();
    }

    private final HikariDataSource dataSource;
    private final AnnotationConfigApplicationContext context;

    private SavingsTestContext(HikariDataSource dataSource, AnnotationConfigApplicationContext context) {
        this.dataSource = dataSource;
        this.context = context;
    }

    /** Creates an empty database in the shared container; returns JDBC url, user and password. */
    public static String[] newDatabase() {
        String database = "savings_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection admin = POSTGRES.createConnection("");
                Statement statement = admin.createStatement()) {
            statement.execute("CREATE DATABASE " + database);
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot create the test database", e);
        }
        return new String[] {
            POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + database + "$1"),
            POSTGRES.getUsername(),
            POSTGRES.getPassword()
        };
    }

    /** Creates a fresh database, migrates it and starts the context. The outbox relay is off. */
    public static SavingsTestContext start() {
        return start(Map.of("savings.outbox.relay.enabled", "false"), null);
    }

    /** Same, with extra beans (for example a KafkaTemplate for the outbox relay tests). */
    public static SavingsTestContext start(Map<String, Object> properties, Class<?> extraConfiguration) {
        String database = "savings_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection admin = POSTGRES.createConnection("");
                Statement statement = admin.createStatement()) {
            statement.execute("CREATE DATABASE " + database);
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot create the test database", e);
        }
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + database + "$1"));
        config.setUsername(POSTGRES.getUsername());
        config.setPassword(POSTGRES.getPassword());
        config.setMaximumPoolSize(30);
        HikariDataSource dataSource = new HikariDataSource(config);
        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .load()
                .migrate();

        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("dataSource", dataSource);
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", properties));
        context.register(Infrastructure.class);
        if (extraConfiguration != null) {
            context.register(extraConfiguration);
        }
        context.refresh();
        return new SavingsTestContext(dataSource, context);
    }

    public <T> T bean(Class<T> type) {
        return context.getBean(type);
    }

    public DataSource dataSource() {
        return dataSource;
    }

    public JdbcClient jdbc() {
        return context.getBean(JdbcClient.class);
    }

    public TransactionTemplate transaction() {
        return new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
    }

    @Override
    public void close() {
        context.close();
        dataSource.close();
    }

    @Configuration
    @EnableTransactionManagement(proxyTargetClass = true)
    // The test classes live in the same packages; their nested configurations must not be picked up
    @ComponentScan(
            basePackages = {"com.solidaria.savings.adapter.output", "com.solidaria.savings.application"},
            excludeFilters =
                    @org.springframework.context.annotation.ComponentScan.Filter(
                            type = org.springframework.context.annotation.FilterType.REGEX,
                            pattern = ".*(Test|Tests|TestSupport|ApplicationFixtures)(\\$.*)?"))
    @Import(DomainServicesConfig.class)
    static class Infrastructure {

        @Bean
        PlatformTransactionManager transactionManager(DataSource dataSource) {
            return new DataSourceTransactionManager(dataSource);
        }

        @Bean
        JdbcClient jdbcClient(DataSource dataSource) {
            return JdbcClient.create(dataSource);
        }

        @Bean
        JsonMapper jsonMapper() {
            return JsonMapper.builder().build();
        }
    }
}

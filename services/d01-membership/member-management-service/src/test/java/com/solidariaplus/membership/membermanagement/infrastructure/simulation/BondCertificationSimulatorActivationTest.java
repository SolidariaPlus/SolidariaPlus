package com.solidariaplus.membership.membermanagement.infrastructure.simulation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Where the simulated decisions of MS-02 may exist. */
class BondCertificationSimulatorActivationTest {
    private static final String ENABLED = "app.simulation.bond-certification.enabled=true";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(JdbcClient.class, () -> mock(JdbcClient.class))
            .withBean(KafkaTemplate.class, () -> mock(KafkaTemplate.class))
            .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
            .withBean(Clock.class, Clock::systemUTC)
            .withUserConfiguration(BondCertificationSimulator.class, SimulationProductionGuard.class);

    @ParameterizedTest
    @ValueSource(strings = {"local", "qa,aws"})
    void existsOnLocalhostAndQaWhenEnabled(String profiles) {
        runner.withPropertyValues("spring.profiles.active=" + profiles, ENABLED)
                .run(context -> assertThat(context).hasSingleBean(BondCertificationSimulator.class));
    }

    @Test
    void isOffUnlessThePropertyAsksForIt() {
        runner.withPropertyValues("spring.profiles.active=local")
                .run(context -> assertThat(context).doesNotHaveBean(BondCertificationSimulator.class));
    }

    @Test
    void doesNotExistWithoutAnAllowedProfile() {
        runner.withPropertyValues(ENABLED)
                .run(context -> assertThat(context).doesNotHaveBean(BondCertificationSimulator.class));
    }

    @Test
    void stopsAProductionStartThatEnablesIt() {
        runner.withPropertyValues("spring.profiles.active=prod,aws", ENABLED)
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void startsInProductionWithoutIt() {
        runner.withPropertyValues("spring.profiles.active=prod,aws")
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(BondCertificationSimulator.class));
    }
}

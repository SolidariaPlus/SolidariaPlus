package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.solidariaplus.membership.membermanagement.infrastructure.simulation.BondCertificationSimulator;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;

/** The simulated decision of MS-02 goes through the real topic, contract check and consumer. */
class BondCertificationSimulatorIntegrationTest extends AcceptanceTestBase {

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Test
    void certifiesAPendingCandidateSoThatTheBoardCanAdmitIt() {
        UUID memberId = candidate().memberId();
        var simulator = new BondCertificationSimulator(jdbc, kafka, mapper, Clock.systemUTC());

        simulator.certifyPendingCandidates();

        await().atMost(PATIENCE)
                .ignoreExceptions()
                .untilAsserted(() -> lifecycle.admit(memberId, certificateNumber(), LocalDate.of(2026, 1, 2)));
        assertThat(status(memberId)).isEqualTo("ACTIVE");
    }
}

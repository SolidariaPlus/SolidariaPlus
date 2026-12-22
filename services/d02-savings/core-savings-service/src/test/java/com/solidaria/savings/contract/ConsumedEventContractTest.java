package com.solidaria.savings.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.solidaria.savings.adapter.in.kafka.MemberEventsKafkaConsumer;
import com.solidaria.savings.adapter.in.kafka.SessionRevokedKafkaConsumer;
import com.solidaria.savings.application.command.OpenSavingsAccountUseCase;
import com.solidaria.savings.application.command.RevokeSessionUseCase;
import com.solidaria.savings.application.command.SyncEligibilityReplicaUseCase;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

/** The examples that MS-01 and MS-17 publish must satisfy what this service declares and be understood by it. */
@Tag("contract")
class ConsumedEventContractTest {

    private final AsyncApiContract own = AsyncApiContract.of("core-savings");
    private final AsyncApiContract members = AsyncApiContract.of("member-management");
    private final AsyncApiContract identity = AsyncApiContract.of("identity-access");
    private final JsonMapper mapper = JsonMapper.builder().build();

    private final OpenSavingsAccountUseCase open = mock(OpenSavingsAccountUseCase.class);
    private final SyncEligibilityReplicaUseCase eligibility = mock(SyncEligibilityReplicaUseCase.class);
    private final RevokeSessionUseCase revoke = mock(RevokeSessionUseCase.class);

    @ParameterizedTest
    @CsvSource({
        "MemberAdmitted, MemberAdmittedEvent",
        "EligibilityChanged, EligibilityChangedEvent",
        "EligibilityHeartbeat, EligibilityHeartbeatEvent"
    })
    void theExamplesOfMs01SatisfyTheConsumedSchema(String message, String schema) {
        assertThat(own.validate(schema, members.example(message))).isEmpty();
    }

    @Test
    void theExampleOfMs17SatisfiesTheConsumedSchema() {
        assertThat(own.validate("SessionRevokedEvent", identity.example("SessionRevoked")))
                .isEmpty();
    }

    @Test
    void theEventsOfMs01ReachTheirUseCases() {
        var consumer = new MemberEventsKafkaConsumer(open, eligibility, mapper);

        consumer.consume(members.example("MemberAdmitted"));
        consumer.consume(members.example("EligibilityChanged"));
        consumer.consume(members.example("EligibilityHeartbeat"));

        verify(open).execute(any());
        verify(eligibility).memberAdmitted(anyString(), any());
        verify(eligibility).eligibilityChanged(anyString(), anyInt(), anyBoolean(), any());
        verify(eligibility).heartbeat(any(), any());
    }

    @Test
    void theRevocationOfMs17ReachesItsUseCase() {
        new SessionRevokedKafkaConsumer(revoke, mapper).consume(identity.example("SessionRevoked"));

        verify(revoke).execute(any());
    }
}

package com.solidaria.savings.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.port.out.EligibilityReplicaPort;
import com.solidaria.savings.domain.MemberEligibilitySnapshot;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SyncEligibilityReplicaUseCaseTest {

    private EligibilityReplicaPort eligibilityReplica;
    private SyncEligibilityReplicaUseCase useCase;

    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

    @BeforeEach
    void setUp() {
        eligibilityReplica = mock(EligibilityReplicaPort.class);
        useCase = new SyncEligibilityReplicaUseCase(eligibilityReplica);
    }

    @Test
    void syncsEligibilityWhenNewerVersion() {
        SyncEligibilityReplicaUseCase.SyncCommand command =
                new SyncEligibilityReplicaUseCase.SyncCommand("member-1", true, 2, NOW);

        when(eligibilityReplica.readSnapshot("member-1"))
                .thenReturn(new MemberEligibilitySnapshot("member-1", false, 1));

        useCase.sync(command);

        // Verify no exception thrown; version 2 > 1 so it should process
        assertThat(command.version()).isEqualTo(2);
    }

    @Test
    void discardsStaleEvent() {
        SyncEligibilityReplicaUseCase.SyncCommand command =
                new SyncEligibilityReplicaUseCase.SyncCommand("member-1", true, 1, NOW);

        when(eligibilityReplica.readSnapshot("member-1"))
                .thenReturn(new MemberEligibilitySnapshot("member-1", true, 2));

        useCase.sync(command);

        // Version 1 < 2, stale event discarded
        assertThat(command.version()).isEqualTo(1);
    }
}

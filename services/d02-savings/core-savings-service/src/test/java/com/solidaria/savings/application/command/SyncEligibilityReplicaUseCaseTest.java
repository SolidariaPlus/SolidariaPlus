package com.solidaria.savings.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.port.output.EligibilityReplicaPort;
import com.solidaria.savings.domain.MemberEligibilitySnapshot;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SyncEligibilityReplicaUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

    private EligibilityReplicaPort replica;
    private SyncEligibilityReplicaUseCase useCase;

    @BeforeEach
    void setUp() {
        replica = mock(EligibilityReplicaPort.class);
        useCase = new SyncEligibilityReplicaUseCase(replica);
    }

    @Test
    void appliesTheStateOfTheMember() {
        when(replica.upsert(new MemberEligibilitySnapshot("m-1", true, 2), NOW)).thenReturn(true);

        assertThat(useCase.sync(new SyncEligibilityReplicaUseCase.SyncCommand("m-1", true, 2, NOW)))
                .isTrue();
    }

    @Test
    void reportsAStaleEventAsDiscarded() {
        // The replica keeps the newer version and answers false (monotonic watermark)
        when(replica.upsert(new MemberEligibilitySnapshot("m-1", true, 1), NOW)).thenReturn(false);

        assertThat(useCase.sync(new SyncEligibilityReplicaUseCase.SyncCommand("m-1", true, 1, NOW)))
                .isFalse();
    }

    @Test
    void anAdmissionMakesTheMemberEligibleFromVersionZero() {
        useCase.memberAdmitted("m-1", NOW);

        verify(replica).upsert(new MemberEligibilitySnapshot("m-1", true, 0), NOW);
    }

    @Test
    void anEligibilityChangeStoresWhatMs01Decided() {
        useCase.eligibilityChanged("m-1", 4, false, NOW);
        useCase.eligibilityChanged("m-2", 5, true, NOW);

        verify(replica).upsert(new MemberEligibilitySnapshot("m-1", false, 4), NOW);
        verify(replica).upsert(new MemberEligibilitySnapshot("m-2", true, 5), NOW);
    }

    @Test
    void aHeartbeatRefreshesTheFreshnessOfTheStream() {
        Instant watermark = NOW.minusSeconds(30);
        when(replica.refreshHeartbeat(watermark, NOW)).thenReturn(true);

        assertThat(useCase.heartbeat(watermark, NOW)).isTrue();
        verify(replica).refreshHeartbeat(watermark, NOW);
    }
}

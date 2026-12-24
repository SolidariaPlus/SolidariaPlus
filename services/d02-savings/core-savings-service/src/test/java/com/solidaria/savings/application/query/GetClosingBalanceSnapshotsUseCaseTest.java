package com.solidaria.savings.application.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.solidaria.savings.application.port.output.ClosingSnapshotPort;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GetClosingBalanceSnapshotsUseCaseTest {

    private ClosingSnapshotPort snapshotPort;
    private GetClosingBalanceSnapshotsUseCase useCase;

    @BeforeEach
    void setUp() {
        snapshotPort = mock(ClosingSnapshotPort.class);
        useCase = new GetClosingBalanceSnapshotsUseCase(snapshotPort);
    }

    @Test
    void returnsEmptySnapshotsWhenNone() {
        GetClosingBalanceSnapshotsUseCase.GetClosingBalanceSnapshotsQuery query =
                new GetClosingBalanceSnapshotsUseCase.GetClosingBalanceSnapshotsQuery(
                        "acc-1", Instant.now().minusSeconds(86400), Instant.now());

        GetClosingBalanceSnapshotsUseCase.GetClosingBalanceSnapshotsResult result = useCase.execute(query);

        assertThat(result.accountId()).isEqualTo("acc-1");
        assertThat(result.snapshots()).isEmpty();
    }
}

package com.solidaria.savings.application.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.ClosingSnapshotPort;
import com.solidaria.savings.domain.BusinessDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GenerateClosingBalanceSnapshotUseCaseTest {

    private AccountProjectionPort projection;
    private ClosingSnapshotPort snapshotPort;
    private GenerateClosingBalanceSnapshotUseCase useCase;

    @BeforeEach
    void setUp() {
        projection = mock(AccountProjectionPort.class);
        snapshotPort = mock(ClosingSnapshotPort.class);
        useCase = new GenerateClosingBalanceSnapshotUseCase(projection, snapshotPort, null);
    }

    @Test
    void generatesSnapshotResult() {
        BusinessDate date = BusinessDate.fromUtcInstant(java.time.Instant.parse("2026-12-11T10:00:00Z"));

        GenerateClosingBalanceSnapshotUseCase.GenerateSnapshotCommand command =
                new GenerateClosingBalanceSnapshotUseCase.GenerateSnapshotCommand(date);

        GenerateClosingBalanceSnapshotUseCase.GenerateSnapshotResult result = useCase.execute(command);

        assertThat(result.businessDate()).isEqualTo(date);
        assertThat(result.idempotent()).isTrue();
    }
}

package com.solidaria.savings.application.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.solidaria.savings.application.port.out.AccountProjectionPort;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GetSettlementPositionUseCaseTest {

    private AccountProjectionPort projection;
    private GetSettlementPositionUseCase useCase;

    @BeforeEach
    void setUp() {
        projection = mock(AccountProjectionPort.class);
        useCase = new GetSettlementPositionUseCase(projection);
    }

    @Test
    void returnsSettlementPositionWithZeroBalances() {
        GetSettlementPositionUseCase.GetSettlementPositionQuery query =
                new GetSettlementPositionUseCase.GetSettlementPositionQuery("acc-1", Instant.now());

        GetSettlementPositionUseCase.SettlementPositionDto result = useCase.execute(query);

        assertThat(result.accountId()).isEqualTo("acc-1");
        assertThat(result.availableBalance().minorUnits()).isEqualTo(0);
        assertThat(result.heldBalance().minorUnits()).isEqualTo(0);
        assertThat(result.totalBalance().minorUnits()).isEqualTo(0);
    }
}

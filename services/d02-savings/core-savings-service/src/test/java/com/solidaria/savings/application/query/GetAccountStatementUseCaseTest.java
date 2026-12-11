package com.solidaria.savings.application.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.solidaria.savings.application.port.out.AccountProjectionPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GetAccountStatementUseCaseTest {

    private AccountProjectionPort projection;
    private GetAccountStatementUseCase useCase;

    @BeforeEach
    void setUp() {
        projection = mock(AccountProjectionPort.class);
        useCase = new GetAccountStatementUseCase(projection);
    }

    @Test
    void returnsStatementWithStatutoryDisclosures() {
        GetAccountStatementUseCase.GetAccountStatementQuery query =
                new GetAccountStatementUseCase.GetAccountStatementQuery("acc-1", null, null, 0, 10);

        GetAccountStatementUseCase.AccountStatementDto result = useCase.execute(query);

        assertThat(result.accountId()).isEqualTo("acc-1");
        assertThat(result.rn0215Disclosure().code()).isEqualTo("RN-02-15");
        assertThat(result.rn0215Disclosure().required()).isTrue();
        assertThat(result.n09Disclosure().code()).isEqualTo("N-09");
        assertThat(result.n11Disclosure().code()).isEqualTo("N-11");
    }
}

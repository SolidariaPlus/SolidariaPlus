package com.solidaria.savings.application.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.StatementEntry;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.StatementQueryPort;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GetAccountStatementUseCaseTest {

    private static final Instant START = Instant.parse("2026-12-01T05:00:00Z");
    private static final Instant END = Instant.parse("2026-12-02T05:00:00Z");

    private AccountProjectionPort projection;
    private StatementQueryPort statementQuery;
    private GetAccountStatementUseCase useCase;

    @BeforeEach
    void setUp() {
        projection = mock(AccountProjectionPort.class);
        statementQuery = mock(StatementQueryPort.class);
        useCase = new GetAccountStatementUseCase(projection, statementQuery);
    }

    private void givenAccount() {
        when(projection.findByAccountId("acc-1"))
                .thenReturn(Optional.of(
                        new AccountProjectionView("acc-1", "mem-1", 9_000, 2_000, 7_000, "ACTIVE", 5, START, START)));
    }

    @Test
    void returnsBalancesMovementsAndStatutoryDisclosures() {
        givenAccount();
        when(statementQuery.balanceBefore("acc-1", START)).thenReturn(10_000L);
        when(statementQuery.balanceBefore("acc-1", END)).thenReturn(9_000L);
        when(statementQuery.findMovements("acc-1", START, END, 0, 10))
                .thenReturn(List.of(new StatementEntry("mv-1", 3, START.plusSeconds(60), "DEBIT", -1_000, "FEE")));

        GetAccountStatementUseCase.AccountStatementDto result =
                useCase.execute(new GetAccountStatementUseCase.GetAccountStatementQuery("acc-1", START, END, 0, 10));

        assertThat(result.accountId()).isEqualTo("acc-1");
        assertThat(result.memberId()).isEqualTo("mem-1");
        assertThat(result.openingBalance().minorUnits()).isEqualTo(10_000);
        assertThat(result.closingBalance().minorUnits()).isEqualTo(9_000);
        assertThat(result.heldBalance().minorUnits()).isEqualTo(2_000);
        assertThat(result.availableBalance().minorUnits()).isEqualTo(7_000);
        assertThat(result.movements()).singleElement().satisfies(m -> {
            assertThat(m.movementId()).isEqualTo("mv-1");
            assertThat(m.amount().minorUnits()).isEqualTo(-1_000);
            assertThat(m.type()).isEqualTo("DEBIT");
            assertThat(m.descriptionCode()).isEqualTo("FEE");
        });
        assertThat(result.rn0215Disclosure().code()).isEqualTo("RN-02-15");
        assertThat(result.rn0215Disclosure().required()).isTrue();
        assertThat(result.n09Disclosure().code()).isEqualTo("N-09");
        assertThat(result.n11Disclosure().code()).isEqualTo("N-11");
    }

    @Test
    void pagesByOffsetOfPageTimesSize() {
        givenAccount();
        when(statementQuery.findMovements("acc-1", START, END, 20, 10)).thenReturn(List.of());

        GetAccountStatementUseCase.AccountStatementDto result =
                useCase.execute(new GetAccountStatementUseCase.GetAccountStatementQuery("acc-1", START, END, 2, 10));

        assertThat(result.movements()).isEmpty();
    }

    @Test
    void rejectsAnUnknownAccount() {
        when(projection.findByAccountId("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(
                        new GetAccountStatementUseCase.GetAccountStatementQuery("missing", START, END, 0, 10)))
                .isInstanceOf(com.solidaria.savings.application.exception.SavingsApplicationException.class)
                .hasMessageContaining("missing");
    }
}

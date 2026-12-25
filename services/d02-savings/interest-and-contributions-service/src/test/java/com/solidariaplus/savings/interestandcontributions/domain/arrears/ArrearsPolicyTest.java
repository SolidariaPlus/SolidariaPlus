package com.solidariaplus.savings.interestandcontributions.domain.arrears;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ArrearsPolicyTest {

    private static final UUID MEMBER = UUID.randomUUID();
    private static final LocalDate DUE_DATE = LocalDate.of(2027, 1, 15);
    private final ArrearsPolicy policy = new ArrearsPolicy(5);
    private final Due due =
            Due.ordinary(UUID.randomUUID(), MEMBER, YearMonth.of(2027, 1), MoneyCents.of(2_000), DUE_DATE);

    @Test
    void flagsOneDayBeyondThePeriodAndReportsItOnce() {
        ArrearsStatus clear = ArrearsStatus.clear(MEMBER);

        assertThat(policy.evaluate(clear, List.of(due), DUE_DATE.plusDays(5)).change())
                .isEqualTo(ArrearsEvaluation.Change.NONE);
        ArrearsEvaluation entered = policy.evaluate(clear, List.of(due), DUE_DATE.plusDays(6));
        ArrearsEvaluation again = policy.evaluate(entered.status(), List.of(due), DUE_DATE.plusDays(30));

        assertThat(entered.change()).isEqualTo(ArrearsEvaluation.Change.ENTERED);
        assertThat(entered.status())
                .isEqualTo(new ArrearsStatus(MEMBER, 1, MoneyCents.of(2_000), DUE_DATE.plusDays(6)));
        assertThat(again.change()).isEqualTo(ArrearsEvaluation.Change.NONE);
        assertThat(again.status().since()).isEqualTo(entered.status().since());
    }

    @Test
    void clearsWhenEveryOverdueDueIsPaid() {
        ArrearsStatus inArrears = new ArrearsStatus(MEMBER, 1, MoneyCents.of(2_000), DUE_DATE.plusDays(6));

        ArrearsEvaluation cleared = policy.evaluate(inArrears, List.of(due.pay(due.amount())), DUE_DATE.plusDays(7));

        assertThat(cleared.change()).isEqualTo(ArrearsEvaluation.Change.CLEARED);
        assertThat(cleared.status().inArrears()).isFalse();
    }

    @Test
    void rejectsANegativePeriod() {
        assertThatThrownBy(() -> new ArrearsPolicy(-1)).isInstanceOf(DomainException.class);
    }
}

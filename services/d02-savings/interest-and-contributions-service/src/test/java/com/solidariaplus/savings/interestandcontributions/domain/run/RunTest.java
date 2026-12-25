package com.solidariaplus.savings.interestandcontributions.domain.run;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.event.DomainEvent;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RunTest {

    private static final Instant NOW = Instant.parse("2027-01-15T06:00:00Z");

    @Test
    void anInterruptedRunKeepsItsCheckpointAndResumes() {
        UUID last = UUID.randomUUID();
        Run failed = Run.start(UUID.randomUUID(), RunType.DAILY_ACCRUAL, "2027-01-14", NOW)
                .advance(last, 500)
                .fail(NOW);

        assertThat(failed.status()).isEqualTo(RunStatus.FAILED);
        assertThat(failed.checkpoint()).isEqualTo(last);
        Run completed = failed.advance(UUID.randomUUID(), 20).complete(NOW);
        assertThat(completed.processed()).isEqualTo(520);
        assertThat(completed.failed()).isEqualTo(1);
        assertThat(completed.isCompleted()).isTrue();
    }

    @Test
    void aCompletedRunDoesNotChange() {
        Run completed = Run.start(UUID.randomUUID(), RunType.MONTHLY_CREDIT, "2027-01", NOW)
                .complete(NOW);

        assertThatThrownBy(() -> completed.advance(UUID.randomUUID(), 1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> completed.fail(NOW)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> completed.complete(NOW)).isInstanceOf(DomainException.class);
    }

    @Test
    void eventsAreNamedAsInTheContractAndKeyedForOrder() {
        UUID id = UUID.randomUUID();
        LocalDate day = LocalDate.of(2027, 1, 14);
        DomainEvent summary = new DomainEvent.DailyAccrualSummary(day, id, "SAVINGS", 10, 1, "SAVINGS@2027-01-01");

        assertThat(summary.name()).isEqualTo("DailyAccrualSummary");
        assertThat(summary.key()).isEqualTo("2027-01-14");
        assertThat(new DomainEvent.MemberInArrears(id, 1, 1, day, NOW).key()).isEqualTo(id.toString());
        assertThat(new DomainEvent.ArrearsCleared(id, NOW).key()).isEqualTo(id.toString());
        assertThat(new DomainEvent.PaymentReversalCompleted(id, id, id, true, null, NOW).key())
                .isEqualTo(id.toString());
    }
}

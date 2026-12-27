package com.solidariaplus.tellertreasury.tellertransactions.domain.session;

import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.NOW;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.SESSION;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.TELLER;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.cents;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class TillSessionTest {

    private final TillSession session =
            TillSession.open(SESSION, TELLER, "ST-01", cents(8000), LocalDate.of(2026, 10, 1), NOW);

    @Test
    void acceptsOperationsOfItsTeller() {
        assertThatCode(() -> session.ensureOperableBy(TELLER)).doesNotThrowAnyException();
    }

    @Test
    void rejectsAnotherTeller() {
        assertThatThrownBy(() -> session.ensureOperableBy(new Subject("other")))
                .extracting("code")
                .isEqualTo(DomainException.Code.TELLER_SESSION_NOT_OPEN);
    }

    @Test
    void rejectsOperationsOnceClosed() {
        TillSession closed = session.close(NOW);

        assertThat(closed.isOpen()).isFalse();
        assertThatThrownBy(() -> closed.ensureOperableBy(TELLER)).isInstanceOf(DomainException.class);
    }
}

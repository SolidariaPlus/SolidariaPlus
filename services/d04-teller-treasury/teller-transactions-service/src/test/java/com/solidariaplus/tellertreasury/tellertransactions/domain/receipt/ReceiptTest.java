package com.solidariaplus.tellertreasury.tellertransactions.domain.receipt;

import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.cents;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import org.junit.jupiter.api.Test;

class ReceiptTest {

    @Test
    void folioCarriesTheSeriesOfItsFinancialYear() {
        assertThat(new Folio(2026, 1)).hasToString("001-000001");
        assertThat(new Folio(2027, 1)).hasToString("002-000001");
        assertThat(Folio.parse("001-000042")).isEqualTo(new Folio(2026, 42));
    }

    @Test
    void rejectsInvalidFolios() {
        assertThatThrownBy(() -> new Folio(2025, 1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Folio(2026, 0)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> Folio.parse("1-1")).isInstanceOf(DomainException.class);
    }

    @Test
    void aModifiedAmountChangesTheSignedContent() {
        TransactionId id = TransactionId.random();
        Folio folio = new Folio(2026, 1);

        assertThat(ReceiptContent.of(folio, id, cents(100)))
                .isEqualTo(ReceiptContent.of(folio, id, cents(100)))
                .isNotEqualTo(ReceiptContent.of(folio, id, cents(101)));
    }

    @Test
    void comparesVerificationCodes() {
        VerificationCode code = VerificationCode.of(new byte[] {10, 11});

        assertThat(code.value()).isEqualTo("0a0b");
        assertThat(code.matches("0a0b")).isTrue();
        assertThat(code.matches("0a0c")).isFalse();
    }
}

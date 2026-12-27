package com.solidariaplus.tellertreasury.tellertransactions.domain.transaction;

import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.MEMBER;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.NOW;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.cents;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.complete;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.completed;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.item;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.origin;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.pending;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.ORDINARY_CONTRIBUTION;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.SAVINGS_DEPOSIT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.VerificationCode;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TransactionTest {

    @Test
    void startsPendingWithoutFolio() {
        Transaction transaction = pending(item(SAVINGS_DEPOSIT, 500));

        assertThat(transaction.status()).isEqualTo(TransactionStatus.PENDING);
        assertThat(transaction.folio()).isEmpty();
        assertThat(transaction.isSettled()).isFalse();
    }

    @Test
    void completesAfterBeingUnresolved() {
        Transaction transaction = pending(item(SAVINGS_DEPOSIT, 500));
        transaction.markUnresolved();
        complete(transaction);

        assertThat(transaction.status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(transaction.folio()).contains(new Folio(2026, 1));
        assertThat(transaction.movementId()).isPresent();
        assertThat(transaction.completedAt()).contains(NOW);
    }

    @Test
    void neverCompletesTwice() {
        Transaction transaction = completed(item(SAVINGS_DEPOSIT, 500));

        assertThatThrownBy(() -> complete(transaction))
                .extracting("code")
                .isEqualTo(DomainException.Code.CONCURRENT_MODIFICATION);
        assertThatThrownBy(transaction::fail).isInstanceOf(DomainException.class);
        assertThatThrownBy(transaction::markUnresolved).isInstanceOf(DomainException.class);
    }

    @Test
    void requiresTheSavingsMovementBeforeCompleting() {
        Transaction savings = pending(item(SAVINGS_DEPOSIT, 500));
        Transaction dues = pending(item(ORDINARY_CONTRIBUTION, 500));
        VerificationCode code = VerificationCode.of(new byte[] {1});

        assertThatThrownBy(() -> savings.complete(new Folio(2026, 1), code, null, NOW))
                .isInstanceOf(DomainException.class);
        assertThatCode(() -> dues.complete(new Folio(2026, 2), code, null, NOW)).doesNotThrowAnyException();
    }

    @Test
    void reversalMovesCashTheOppositeWayWithNewItemIds() {
        Transaction original = completed(item(SAVINGS_DEPOSIT, 500));

        Transaction reversal =
                Transaction.reversalOf(original, TransactionId.random(), UUID.randomUUID(), origin(), UUID::randomUUID);

        assertThat(reversal.kind()).isEqualTo(TransactionKind.REVERSAL);
        assertThat(reversal.direction()).isEqualTo(Direction.OUT);
        assertThat(reversal.total()).isEqualTo(cents(500));
        assertThat(reversal.reverses()).contains(original.id());
        assertThat(reversal.items().items().getFirst().itemId())
                .isNotEqualTo(original.items().items().getFirst().itemId());
    }

    @Test
    void onlyCompletedOperationsCanBeReversed() {
        Transaction pending = pending(item(SAVINGS_DEPOSIT, 500));

        assertThatThrownBy(pending::markReversed).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> Transaction.reversalOf(
                        pending, TransactionId.random(), UUID.randomUUID(), origin(), UUID::randomUUID))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void aRepeatedKeyMustCarryTheSameRequest() {
        TransactionItem deposit = item(SAVINGS_DEPOSIT, 500);
        Transaction transaction = pending(deposit);

        assertThatCode(() -> transaction.ensureSameRequest(MEMBER, new TransactionItems(List.of(deposit))))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> transaction.ensureSameRequest(
                        MEMBER, new TransactionItems(List.of(item(SAVINGS_DEPOSIT, 501)))))
                .extracting("code")
                .isEqualTo(DomainException.Code.IDEMPOTENCY_KEY_REUSED);
        assertThatThrownBy(() -> transaction.ensureSameRequest(
                        new MemberId(UUID.randomUUID()), new TransactionItems(List.of(deposit))))
                .isInstanceOf(DomainException.class);
    }
}

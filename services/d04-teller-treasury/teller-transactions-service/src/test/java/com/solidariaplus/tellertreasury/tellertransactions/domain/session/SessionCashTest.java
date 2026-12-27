package com.solidariaplus.tellertreasury.tellertransactions.domain.session;

import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.cents;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.complete;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.completed;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.item;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.origin;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.pending;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.SAVINGS_DEPOSIT;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.SAVINGS_WITHDRAWAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SessionCashTest {

    @Test
    void rejectsPayingMoreThanTheSessionHolds() {
        SessionCash cash = SessionCash.of(cents(8000), List.of());

        assertThatThrownBy(() -> cash.ensureCanPayOut(cents(10000)))
                .extracting("code")
                .isEqualTo(DomainException.Code.TELLER_SESSION_CASH_INSUFFICIENT);
        assertThatCode(() -> cash.ensureCanPayOut(cents(8000))).doesNotThrowAnyException();
    }

    @Test
    void reservesUnsettledWithdrawalsButNotUnsettledDeposits() {
        Transaction withdrawal = pending(item(SAVINGS_WITHDRAWAL, 3000));
        Transaction deposit = pending(item(SAVINGS_DEPOSIT, 5000));
        deposit.markUnresolved();

        SessionCash cash = cashOf(10000, withdrawal, deposit);

        assertThat(cash.available()).isEqualTo(cents(7000));
        assertThat(cash.summary().unresolved()).isEqualTo(2);
        assertThatThrownBy(cash::ensureClosable)
                .extracting("code")
                .isEqualTo(DomainException.Code.TELLER_OPERATION_UNRESOLVED);
    }

    @Test
    void summarisesReceivedPaidAndReversedCash() {
        Transaction deposit = completed(item(SAVINGS_DEPOSIT, 5000));
        Transaction withdrawal = completed(item(SAVINGS_WITHDRAWAL, 2000));
        Transaction failed = pending(item(SAVINGS_WITHDRAWAL, 900));
        failed.fail();
        Transaction reversal =
                Transaction.reversalOf(deposit, TransactionId.random(), UUID.randomUUID(), origin(), UUID::randomUUID);
        complete(reversal);
        deposit.markReversed();

        SessionCash cash = cashOf(2000, deposit, withdrawal, failed, reversal);

        assertThat(cash.summary()).isEqualTo(new SessionCashSummary(5000, 2000, 5000, -2000, 3, 0));
        assertThat(cash.available()).isEqualTo(cents(0));
        assertThatCode(cash::ensureClosable).doesNotThrowAnyException();
    }

    @Test
    void enforcesTheSingleOperationLimit() {
        CashLimitPolicy policy = new CashLimitPolicy(cents(50000));

        assertThatCode(() -> policy.ensureWithinLimit(cents(50000))).doesNotThrowAnyException();
        assertThatThrownBy(() -> policy.ensureWithinLimit(cents(50001)))
                .extracting("code")
                .isEqualTo(DomainException.Code.TELLER_SINGLE_OPERATION_LIMIT_EXCEEDED);
    }

    private static SessionCash cashOf(long openingCents, Transaction... transactions) {
        return SessionCash.of(
                cents(openingCents),
                Arrays.stream(transactions).map(CashFlow::of).toList());
    }
}

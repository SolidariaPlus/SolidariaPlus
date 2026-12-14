package com.solidaria.savings.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidaria.savings.domain.command.ApplyInterestCommand;
import com.solidaria.savings.domain.command.CreditAccountCommand;
import com.solidaria.savings.domain.command.DebitAccountCommand;
import com.solidaria.savings.domain.command.OpenAccountCommand;
import com.solidaria.savings.domain.command.PlaceHoldCommand;
import com.solidaria.savings.domain.command.ReleaseHoldCommand;
import com.solidaria.savings.domain.event.AccountCreditedEvent;
import com.solidaria.savings.domain.event.AccountDebitedEvent;
import com.solidaria.savings.domain.event.AccountOpenedEvent;
import com.solidaria.savings.domain.event.DomainEvent;
import com.solidaria.savings.domain.event.HoldPlacedEvent;
import com.solidaria.savings.domain.event.HoldReleasedEvent;
import com.solidaria.savings.domain.event.InterestCreditedEvent;
import com.solidaria.savings.domain.exception.AccountAlreadyOpenedException;
import com.solidaria.savings.domain.exception.HoldAlreadyReleasedException;
import com.solidaria.savings.domain.exception.InsufficientAvailableBalanceException;
import com.solidaria.savings.domain.exception.NegativeBalanceException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SavingsAccountTest {

    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
    private static final String ACCOUNT_ID = "acc-1";
    private static final String MEMBER_ID = "member-1";

    @Test
    void openAccountCreatesActiveAccount() {
        SavingsAccount account = new SavingsAccount();
        AccountOpenedEvent event =
                account.open(new OpenAccountCommand(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(5000), "USD", NOW));

        assertThat(event.accountId()).isEqualTo(ACCOUNT_ID);
        assertThat(event.memberId()).isEqualTo(MEMBER_ID);
        assertThat(event.openingBalance().cents()).isEqualTo(5000);
        assertThat(event.status()).isEqualTo(AccountStatus.ACTIVE);

        account.apply(event);

        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(account.getBalanceCents().cents()).isEqualTo(5000);
        assertThat(account.getAvailableCents().cents()).isEqualTo(5000);
        assertThat(account.getVersion()).isEqualTo(1);
    }

    @Test
    void openAccountTwiceThrows() {
        SavingsAccount account = new SavingsAccount();
        account.open(new OpenAccountCommand(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(5000), "USD", NOW));
        account.apply(
                new AccountOpenedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE));

        assertThatThrownBy(() ->
                        account.open(new OpenAccountCommand(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(3000), "USD", NOW)))
                .isInstanceOf(AccountAlreadyOpenedException.class);
    }

    @Test
    void creditIncreasesBalance() {
        SavingsAccount account = new SavingsAccount();
        account.apply(
                new AccountOpenedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE));

        AccountCreditedEvent event = account.credit(
                new CreditAccountCommand(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(2000), "USD", "DESC", "idem-1", NOW));

        account.apply(event);

        assertThat(account.getBalanceCents().cents()).isEqualTo(7000);
        assertThat(account.getAvailableCents().cents()).isEqualTo(7000);
        assertThat(event.amount().cents()).isEqualTo(2000);
    }

    @Test
    void debitReducesBalance() {
        SavingsAccount account = new SavingsAccount();
        account.apply(
                new AccountOpenedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE));
        account.apply(
                new AccountCreditedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(2000), "USD", "DESC", "idem-1", NOW));

        AccountDebitedEvent event = account.debit(
                new DebitAccountCommand(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(1000), "USD", "DESC", "idem-2", NOW));

        account.apply(event);

        assertThat(account.getBalanceCents().cents()).isEqualTo(6000);
        assertThat(account.getAvailableCents().cents()).isEqualTo(6000);
    }

    @Test
    void debitAboveBalanceThrows() {
        SavingsAccount account = new SavingsAccount();
        account.apply(
                new AccountOpenedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE));

        assertThatThrownBy(() -> account.debit(new DebitAccountCommand(
                        ACCOUNT_ID, MEMBER_ID, MoneyCents.of(6000), "USD", "DESC", "idem-1", NOW)))
                .isInstanceOf(NegativeBalanceException.class);
    }

    @Test
    void debitAboveAvailableBalanceThrows() {
        SavingsAccount account = new SavingsAccount();
        account.apply(
                new AccountOpenedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE));
        account.apply(new HoldPlacedEvent(
                ACCOUNT_ID,
                MEMBER_ID,
                "hold-1",
                HoldType.COLLATERAL,
                MoneyCents.of(4000),
                NOW.plusSeconds(3600),
                "REASON",
                "idem-0",
                NOW));

        assertThatThrownBy(() -> account.debit(new DebitAccountCommand(
                        ACCOUNT_ID, MEMBER_ID, MoneyCents.of(2000), "USD", "DESC", "idem-1", NOW)))
                .isInstanceOf(InsufficientAvailableBalanceException.class);
    }

    @Test
    void placeHoldReducesAvailableBalance() {
        SavingsAccount account = new SavingsAccount();
        account.apply(
                new AccountOpenedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE));

        HoldPlacedEvent event = account.placeHold(new PlaceHoldCommand(
                ACCOUNT_ID,
                MEMBER_ID,
                "hold-1",
                HoldType.COLLATERAL,
                MoneyCents.of(1000),
                NOW.plusSeconds(3600),
                "REASON",
                "idem-1",
                NOW));

        account.apply(event);

        assertThat(account.getHeldCents().cents()).isEqualTo(1000);
        assertThat(account.getAvailableCents().cents()).isEqualTo(4000);
        assertThat(account.getBalanceCents().cents()).isEqualTo(5000);
    }

    @Test
    void releaseHoldRestoresAvailableBalance() {
        SavingsAccount account = new SavingsAccount();
        account.apply(
                new AccountOpenedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE));
        account.apply(new HoldPlacedEvent(
                ACCOUNT_ID,
                MEMBER_ID,
                "hold-1",
                HoldType.COLLATERAL,
                MoneyCents.of(1000),
                NOW.plusSeconds(3600),
                "REASON",
                "idem-1",
                NOW));

        HoldReleasedEvent event = account.releaseHold(
                new ReleaseHoldCommand(ACCOUNT_ID, MEMBER_ID, "hold-1", "idem-2", NOW.plusSeconds(3600)));

        account.apply(event);

        assertThat(account.getHeldCents().cents()).isEqualTo(0);
        assertThat(account.getAvailableCents().cents()).isEqualTo(5000);
    }

    @Test
    void releaseAlreadyReleasedHoldThrows() {
        SavingsAccount account = new SavingsAccount();
        account.apply(
                new AccountOpenedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE));
        account.apply(new HoldPlacedEvent(
                ACCOUNT_ID,
                MEMBER_ID,
                "hold-1",
                HoldType.COLLATERAL,
                MoneyCents.of(1000),
                NOW.plusSeconds(3600),
                "REASON",
                "idem-1",
                NOW));
        account.apply(account.releaseHold(new ReleaseHoldCommand(ACCOUNT_ID, MEMBER_ID, "hold-1", "idem-2", NOW)));

        assertThatThrownBy(() ->
                        account.releaseHold(new ReleaseHoldCommand(ACCOUNT_ID, MEMBER_ID, "hold-1", "idem-3", NOW)))
                .isInstanceOf(HoldAlreadyReleasedException.class);
    }

    @Test
    void applyInterestIncreasesBalance() {
        SavingsAccount account = new SavingsAccount();
        account.apply(
                new AccountOpenedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE));

        InterestCreditedEvent event =
                account.applyInterest(new ApplyInterestCommand(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(250), "USD", NOW));

        account.apply(event);

        assertThat(account.getBalanceCents().cents()).isEqualTo(5250);
        assertThat(account.getAvailableCents().cents()).isEqualTo(5250);
    }

    @Test
    void replayProducesIdenticalState() {
        List<DomainEvent> events = new ArrayList<>();
        events.add(
                new AccountOpenedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE));
        events.add(new AccountCreditedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(2000), "USD", "DESC", "idem-1", NOW));
        events.add(new AccountDebitedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(500), "USD", "DESC", "idem-2", NOW));
        events.add(new HoldPlacedEvent(
                ACCOUNT_ID,
                MEMBER_ID,
                "hold-1",
                HoldType.COLLATERAL,
                MoneyCents.of(1000),
                NOW.plusSeconds(3600),
                "REASON",
                "idem-3",
                NOW));

        SavingsAccount account1 = new SavingsAccount();
        for (DomainEvent e : events) {
            account1.apply(e);
        }

        SavingsAccount account2 = new SavingsAccount();
        for (DomainEvent e : events) {
            account2.apply(e);
        }

        assertThat(account2.getBalanceCents()).isEqualTo(account1.getBalanceCents());
        assertThat(account2.getAvailableCents()).isEqualTo(account1.getAvailableCents());
        assertThat(account2.getHeldCents()).isEqualTo(account1.getHeldCents());
        assertThat(account2.getVersion()).isEqualTo(account1.getVersion());
        assertThat(account2.getStatus()).isEqualTo(account1.getStatus());
    }

    @Test
    void availableCentsDerivedFromBalanceMinusHeld() {
        SavingsAccount account = new SavingsAccount();
        account.apply(
                new AccountOpenedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE));
        account.apply(new HoldPlacedEvent(
                ACCOUNT_ID,
                MEMBER_ID,
                "hold-1",
                HoldType.COLLATERAL,
                MoneyCents.of(1000),
                NOW.plusSeconds(3600),
                "REASON",
                "idem-1",
                NOW));

        assertThat(account.getAvailableCents().cents()).isEqualTo(4000);
        assertThat(account.getBalanceCents().cents()).isEqualTo(5000);
        assertThat(account.getHeldCents().cents()).isEqualTo(1000);
    }

    @Test
    void creditOnInactiveAccountThrows() {
        SavingsAccount account = new SavingsAccount();
        assertThatThrownBy(() -> account.credit(new CreditAccountCommand(
                        ACCOUNT_ID, MEMBER_ID, MoneyCents.of(1000), "USD", "DESC", "idem-1", NOW)))
                .isInstanceOf(com.solidaria.savings.domain.exception.InvalidAccountStateException.class);
    }
}

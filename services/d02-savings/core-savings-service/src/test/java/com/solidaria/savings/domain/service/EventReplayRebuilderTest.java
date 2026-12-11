package com.solidaria.savings.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.AccountCreditedEvent;
import com.solidaria.savings.domain.event.AccountDebitedEvent;
import com.solidaria.savings.domain.event.AccountOpenedEvent;
import com.solidaria.savings.domain.event.DomainEvent;
import com.solidaria.savings.domain.event.HoldPlacedEvent;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class EventReplayRebuilderTest {

    private final EventReplayRebuilder rebuilder = new EventReplayRebuilder();
    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
    private static final String ACCOUNT_ID = "acc-1";
    private static final String MEMBER_ID = "member-1";

    @Test
    void rebuildFromEmptyEventsReturnsNewAccount() {
        SavingsAccount account = rebuilder.rebuild(List.of());
        assertThat(account.getBalanceCents().isZero()).isTrue();
        assertThat(account.getVersion()).isEqualTo(0);
    }

    @Test
    void rebuildFromSingleEvent() {
        List<DomainEvent> events = List.of(new AccountOpenedEvent(
                ACCOUNT_ID,
                MEMBER_ID,
                MoneyCents.of(5000),
                "USD",
                NOW,
                com.solidaria.savings.domain.AccountStatus.ACTIVE));

        SavingsAccount account = rebuilder.rebuild(events);

        assertThat(account.getAccountId()).isEqualTo(ACCOUNT_ID);
        assertThat(account.getMemberId()).isEqualTo(MEMBER_ID);
        assertThat(account.getBalanceCents().cents()).isEqualTo(5000);
        assertThat(account.getStatus()).isEqualTo(com.solidaria.savings.domain.AccountStatus.ACTIVE);
        assertThat(account.getVersion()).isEqualTo(1);
    }

    @Test
    void rebuildFromMultipleEventsProducesCorrectState() {
        List<DomainEvent> events = List.of(
                new AccountOpenedEvent(
                        ACCOUNT_ID,
                        MEMBER_ID,
                        MoneyCents.of(5000),
                        "USD",
                        NOW,
                        com.solidaria.savings.domain.AccountStatus.ACTIVE),
                new AccountCreditedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(2000), "USD", "DESC", "idem-1", NOW),
                new AccountDebitedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(500), "USD", "DESC", "idem-2", NOW),
                new HoldPlacedEvent(
                        ACCOUNT_ID,
                        MEMBER_ID,
                        "hold-1",
                        HoldType.COLLATERAL,
                        MoneyCents.of(1000),
                        NOW.plusSeconds(3600),
                        "REASON",
                        "idem-3",
                        NOW));

        SavingsAccount account = rebuilder.rebuild(events);

        assertThat(account.getBalanceCents().cents()).isEqualTo(6500); // 5000 + 2000 - 500
        assertThat(account.getAvailableCents().cents()).isEqualTo(5500); // 6500 - 1000 held
        assertThat(account.getHeldCents().cents()).isEqualTo(1000);
        assertThat(account.getVersion()).isEqualTo(4);
    }

    @Test
    void replayIsDeterministic() {
        List<DomainEvent> events = List.of(
                new AccountOpenedEvent(
                        ACCOUNT_ID,
                        MEMBER_ID,
                        MoneyCents.of(5000),
                        "USD",
                        NOW,
                        com.solidaria.savings.domain.AccountStatus.ACTIVE),
                new AccountCreditedEvent(ACCOUNT_ID, MEMBER_ID, MoneyCents.of(2000), "USD", "DESC", "idem-1", NOW));

        SavingsAccount first = rebuilder.rebuild(events);
        SavingsAccount second = rebuilder.rebuild(events);

        assertThat(second.getBalanceCents()).isEqualTo(first.getBalanceCents());
        assertThat(second.getAvailableCents()).isEqualTo(first.getAvailableCents());
        assertThat(second.getHeldCents()).isEqualTo(first.getHeldCents());
        assertThat(second.getVersion()).isEqualTo(first.getVersion());
    }

    @Test
    void rebuildThrowsOnNullEvents() {
        assertThatThrownBy(() -> rebuilder.rebuild(null)).isInstanceOf(NullPointerException.class);
    }
}

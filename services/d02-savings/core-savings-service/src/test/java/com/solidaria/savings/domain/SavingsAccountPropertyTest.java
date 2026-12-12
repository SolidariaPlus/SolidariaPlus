package com.solidaria.savings.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidaria.savings.domain.command.CreditAccountCommand;
import com.solidaria.savings.domain.command.DebitAccountCommand;
import com.solidaria.savings.domain.command.OpenAccountCommand;
import com.solidaria.savings.domain.command.PlaceHoldCommand;
import com.solidaria.savings.domain.command.ReleaseHoldCommand;
import com.solidaria.savings.domain.event.DomainEvent;
import com.solidaria.savings.domain.exception.DomainException;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * RNF-03-06: whatever the sequence of credits, debits, holds and releases, the account never has a negative
 * balance or held amount, available == balance - held, and replaying its events gives the same state to the cent.
 */
class SavingsAccountPropertyTest {

    private static final Instant T0 = Instant.parse("2026-12-01T15:00:00Z");
    private static final String ACCOUNT = "11111111-1111-1111-1111-111111111111";
    private static final String MEMBER = "22222222-2222-2222-2222-222222222222";

    sealed interface Op permits Credit, Debit, Hold, Release {}

    record Credit(long cents) implements Op {}

    record Debit(long cents) implements Op {}

    record Hold(long cents, HoldType type) implements Op {}

    record Release() implements Op {}

    @Provide
    Arbitrary<List<Op>> operations() {
        Arbitrary<Op> credit = Arbitraries.longs().between(1, 500_000).map(Credit::new);
        Arbitrary<Op> debit = Arbitraries.longs().between(1, 500_000).map(Debit::new);
        Arbitrary<Op> hold = Arbitraries.longs()
                .between(1, 500_000)
                .flatMap(cents -> Arbitraries.of(HoldType.class).map(type -> new Hold(cents, type)));
        Arbitrary<Op> release = Arbitraries.just(new Release());
        return Arbitraries.oneOf(credit, debit, hold, release)
                .list()
                .ofMinSize(1)
                .ofMaxSize(60);
    }

    @Property(tries = 1_000)
    void balanceHeldAndAvailableKeepTheirInvariantsForAnySequence(@ForAll("operations") List<Op> operations) {
        SavingsAccount account = new SavingsAccount();
        List<DomainEvent> events = new ArrayList<>();
        accept(account, events, account.open(new OpenAccountCommand(ACCOUNT, MEMBER, MoneyCents.of(0), "USD", T0)));

        long modelBalance = 0;
        int step = 0;
        for (Op op : operations) {
            Instant at = T0.plusSeconds(++step);
            long balanceBefore = account.getBalanceCents().cents();
            long heldBefore = account.getHeldCents().cents();
            int versionBefore = account.getVersion();
            try {
                switch (op) {
                    case Credit c -> {
                        accept(
                                account,
                                events,
                                account.credit(new CreditAccountCommand(
                                        ACCOUNT, MEMBER, MoneyCents.of(c.cents()), "USD", "DEPOSIT", key(), at)));
                        modelBalance += c.cents();
                    }
                    case Debit d -> {
                        accept(
                                account,
                                events,
                                account.debit(
                                        new DebitAccountCommand(
                                                ACCOUNT,
                                                MEMBER,
                                                MoneyCents.of(d.cents()),
                                                "USD",
                                                "WITHDRAWAL",
                                                key(),
                                                at),
                                        MoneyCents.of(0)));
                        modelBalance -= d.cents();
                    }
                    case Hold h -> {
                        // the application layer only holds what is available; model that guard here
                        com.solidaria.savings.domain.Hold existing =
                                account.getActiveHolds().get(h.type());
                        if (h.cents() > account.getAvailableCents().cents()
                                || (existing != null && !existing.released())) {
                            continue;
                        }
                        accept(
                                account,
                                events,
                                account.placeHold(new PlaceHoldCommand(
                                        ACCOUNT,
                                        MEMBER,
                                        UUID.randomUUID().toString(),
                                        h.type(),
                                        MoneyCents.of(h.cents()),
                                        at.plusSeconds(3_600),
                                        "LOAN",
                                        key(),
                                        at)));
                    }
                    case Release ignored ->
                        accept(
                                account,
                                events,
                                account.releaseHold(new ReleaseHoldCommand(
                                        ACCOUNT, MEMBER, UUID.randomUUID().toString(), key(), at)));
                }
                assertThat(account.getVersion()).isEqualTo(versionBefore + 1);
            } catch (DomainException | IllegalArgumentException rejected) {
                // a rejected command must leave the account exactly as it was
                assertThat(account.getBalanceCents().cents()).isEqualTo(balanceBefore);
                assertThat(account.getHeldCents().cents()).isEqualTo(heldBefore);
                assertThat(account.getVersion()).isEqualTo(versionBefore);
            }
            assertInvariants(account, modelBalance);
        }

        SavingsAccount replayed = new EventReplayRebuilder().rebuild(events);
        assertThat(replayed.getBalanceCents()).isEqualTo(account.getBalanceCents());
        assertThat(replayed.getHeldCents()).isEqualTo(account.getHeldCents());
        assertThat(replayed.getAvailableCents()).isEqualTo(account.getAvailableCents());
        assertThat(replayed.getVersion()).isEqualTo(account.getVersion());
    }

    private static void accept(SavingsAccount account, List<DomainEvent> events, DomainEvent event) {
        account.apply(event);
        events.add(event);
    }

    private static void assertInvariants(SavingsAccount account, long modelBalance) {
        long balance = account.getBalanceCents().cents();
        long held = account.getHeldCents().cents();
        assertThat(balance).as("balanceCents >= 0").isGreaterThanOrEqualTo(0);
        assertThat(held).as("heldCents >= 0").isGreaterThanOrEqualTo(0);
        assertThat(account.getAvailableCents().cents())
                .as("available == balance - held")
                .isEqualTo(balance - held);
        assertThat(balance).as("balance equals the independent model").isEqualTo(modelBalance);
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }
}

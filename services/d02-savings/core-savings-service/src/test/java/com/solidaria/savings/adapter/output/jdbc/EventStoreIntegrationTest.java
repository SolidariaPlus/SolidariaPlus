package com.solidaria.savings.adapter.output.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.domain.AccountStatus;
import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.AccountCreditedEvent;
import com.solidaria.savings.domain.event.AccountDebitedEvent;
import com.solidaria.savings.domain.event.AccountOpenedEvent;
import com.solidaria.savings.domain.event.DomainEvent;
import com.solidaria.savings.domain.event.HoldPlacedEvent;
import com.solidaria.savings.domain.event.HoldReleasedEvent;
import com.solidaria.savings.domain.event.InterestCreditedEvent;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import com.solidaria.savings.support.SavingsTestContext;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;

/** Event store on a real PostgreSQL: ordering, round trip, business date and the append-only trigger (RNF-03-04). */
@Tag("integration")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EventStoreIntegrationTest {

    private static final Instant T0 = Instant.parse("2026-12-01T15:00:00Z");

    private SavingsTestContext ctx;
    private AccountEventStorePort store;

    @BeforeAll
    void start() {
        ctx = SavingsTestContext.start();
        store = ctx.bean(AccountEventStorePort.class);
    }

    @AfterAll
    void stop() {
        ctx.close();
    }

    private static String id() {
        return UUID.randomUUID().toString();
    }

    private void append(DomainEvent... events) {
        ctx.transaction().executeWithoutResult(status -> store.append(List.of(events)));
    }

    @Test
    void storesEventsWithConsecutiveSequencesAndLoadsThemBackIdentical() {
        String account = id();
        String member = id();
        AccountOpenedEvent opened =
                new AccountOpenedEvent(account, member, MoneyCents.of(0), "USD", T0, AccountStatus.ACTIVE);
        AccountCreditedEvent credited = new AccountCreditedEvent(
                account, member, MoneyCents.of(10_000), "USD", "DEPOSIT", id(), T0.plusSeconds(1));
        AccountDebitedEvent debited = new AccountDebitedEvent(
                account, member, MoneyCents.of(2_550), "USD", "WITHDRAWAL", id(), T0.plusSeconds(2));
        String holdId = id();
        HoldPlacedEvent held = new HoldPlacedEvent(
                account,
                member,
                holdId,
                HoldType.COLLATERAL,
                MoneyCents.of(1_000),
                T0.plusSeconds(86_400),
                "LOAN",
                id(),
                T0.plusSeconds(3));
        HoldReleasedEvent released =
                new HoldReleasedEvent(account, member, holdId, MoneyCents.of(1_000), T0.plusSeconds(4));
        InterestCreditedEvent interest =
                new InterestCreditedEvent(account, member, MoneyCents.of(37), "USD", T0.plusSeconds(5));

        append(opened, credited);
        append(debited, held, released, interest);

        assertThat(store.loadEvents(account)).containsExactly(opened, credited, debited, held, released, interest);
        List<Long> sequences = ctx.jdbc()
                .sql("SELECT sequence_number FROM savings_account_events WHERE account_id = :id ORDER BY 1")
                .param("id", UUID.fromString(account))
                .query(Long.class)
                .list();
        assertThat(sequences).containsExactly(1L, 2L, 3L, 4L, 5L, 6L);
    }

    @Test
    void replayingTheStoredEventsRebuildsTheBalanceToTheCent() {
        String account = id();
        String member = id();
        append(
                new AccountOpenedEvent(account, member, MoneyCents.of(0), "USD", T0, AccountStatus.ACTIVE),
                new AccountCreditedEvent(
                        account, member, MoneyCents.of(10_000), "USD", "DEPOSIT", id(), T0.plusSeconds(1)),
                new AccountDebitedEvent(
                        account, member, MoneyCents.of(2_550), "USD", "WITHDRAWAL", id(), T0.plusSeconds(2)),
                new InterestCreditedEvent(account, member, MoneyCents.of(37), "USD", T0.plusSeconds(3)));

        SavingsAccount rebuilt = new EventReplayRebuilder().rebuild(store.loadEvents(account));

        assertThat(rebuilt.getBalanceCents()).isEqualTo(MoneyCents.of(7_487));
        assertThat(rebuilt.getAvailableCents()).isEqualTo(MoneyCents.of(7_487));
        assertThat(rebuilt.getVersion()).isEqualTo(4);
    }

    @Test
    void keepsSpecialCharactersOfTextFieldsIntact() {
        String account = id();
        String member = id();
        String awkward = "He said \"hi\" \\ ñ <b>&</b> '; DROP TABLE x; --";
        AccountCreditedEvent credited =
                new AccountCreditedEvent(account, member, MoneyCents.of(1), "USD", awkward, id(), T0);

        append(credited);

        assertThat(store.loadEvents(account)).containsExactly(credited);
    }

    @Test
    void separatesBusinessDatesAtTheGuayaquilMidnight() {
        String account = id();
        String member = id();
        // 04:59:59.999Z is still 23:59:59.999 of Dec 1 in Guayaquil (UTC-5); 05:00:00Z is Dec 2 (ADR-067).
        Instant lastMomentOfDec1 = Instant.parse("2026-12-02T04:59:59.999Z");
        Instant firstMomentOfDec2 = Instant.parse("2026-12-02T05:00:00Z");
        append(
                new AccountCreditedEvent(account, member, MoneyCents.of(1), "USD", "A", id(), lastMomentOfDec1),
                new AccountCreditedEvent(account, member, MoneyCents.of(2), "USD", "B", id(), firstMomentOfDec2));

        List<LocalDate> dates = ctx.jdbc()
                .sql("SELECT business_date FROM savings_account_events WHERE account_id = :id ORDER BY sequence_number")
                .param("id", UUID.fromString(account))
                .query(LocalDate.class)
                .list();

        assertThat(dates).containsExactly(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-02"));
    }

    @Test
    void anEmptyAccountHasNoEvents() {
        assertThat(store.loadEvents(id())).isEmpty();
    }

    @Test
    void appendRequiresATransaction() {
        String account = id();

        assertThatThrownBy(() -> store.append(
                        List.of(new AccountCreditedEvent(account, id(), MoneyCents.of(1), "USD", "A", id(), T0))))
                .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
    }

    @Test
    void rejectsTwoWritersThatClaimTheSameSequence() {
        String account = id();
        String member = id();
        append(new AccountOpenedEvent(account, member, MoneyCents.of(0), "USD", T0, AccountStatus.ACTIVE));

        assertThatThrownBy(() -> ctx.jdbc()
                        .sql("""
                                INSERT INTO savings_account_events
                                    (event_id, account_id, sequence_number, event_type, payload_json,
                                     occurred_at, business_date, correlation_id)
                                VALUES (gen_random_uuid(), :id, 1, 'AccountCredited', '{}', NOW(), CURRENT_DATE, 'c')
                                """)
                        .param("id", UUID.fromString(account))
                        .update())
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void theDatabaseRejectsUpdateOfAnEvent() {
        String account = seedOneEvent();

        assertThatThrownBy(() -> ctx.jdbc()
                        .sql("UPDATE savings_account_events SET event_type = 'Tampered' WHERE account_id = :id")
                        .param("id", UUID.fromString(account))
                        .update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");
    }

    @Test
    void theDatabaseRejectsDeleteOfAnEvent() {
        String account = seedOneEvent();

        assertThatThrownBy(() -> ctx.jdbc()
                        .sql("DELETE FROM savings_account_events WHERE account_id = :id")
                        .param("id", UUID.fromString(account))
                        .update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");
        assertThat(store.loadEvents(account)).hasSize(1);
    }

    @Test
    void theDatabaseRejectsTruncateOfTheStream() {
        seedOneEvent();

        assertThatThrownBy(
                        () -> ctx.jdbc().sql("TRUNCATE savings_account_events").update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");
    }

    private String seedOneEvent() {
        String account = id();
        append(new AccountCreditedEvent(account, id(), MoneyCents.of(5), "USD", "SEED", id(), T0));
        return account;
    }
}

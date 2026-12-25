package com.solidaria.savings.adapter.output.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.ClosingSnapshotView;
import com.solidaria.savings.application.IdempotencyRecord;
import com.solidaria.savings.application.StatementEntry;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.ClosingSnapshotPort;
import com.solidaria.savings.application.port.output.EligibilityReplicaPort;
import com.solidaria.savings.application.port.output.HoldPort;
import com.solidaria.savings.application.port.output.ProcessedEventPort;
import com.solidaria.savings.application.port.output.RegulatoryParameterPort;
import com.solidaria.savings.application.port.output.RevokedSessionPort;
import com.solidaria.savings.application.port.output.StatementQueryPort;
import com.solidaria.savings.application.port.output.TotalDepositsControlPort;
import com.solidaria.savings.domain.AccountStatus;
import com.solidaria.savings.domain.BusinessDate;
import com.solidaria.savings.domain.Hold;
import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MemberEligibilitySnapshot;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.RegulatoryParameterSet;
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
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;

/** The JDBC adapters against a real PostgreSQL (Testcontainers) with the Flyway schema. */
@Tag("integration")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class JdbcAdaptersIntegrationTest {

    private static final Instant T0 = Instant.parse("2026-12-01T15:00:00Z");

    private SavingsTestContext ctx;
    private AccountProjectionPort projection;
    private AccountEventStorePort events;

    @BeforeAll
    void start() {
        ctx = SavingsTestContext.start();
        projection = ctx.bean(AccountProjectionPort.class);
        events = ctx.bean(AccountEventStorePort.class);
    }

    @AfterAll
    void stop() {
        ctx.close();
    }

    private static String id() {
        return UUID.randomUUID().toString();
    }

    private SavingsAccount openAccount(String account, String member, long openingCents) {
        SavingsAccount state = new SavingsAccount();
        state.apply(
                new AccountOpenedEvent(account, member, MoneyCents.of(openingCents), "USD", T0, AccountStatus.ACTIVE));
        return state;
    }

    // ---- projection ----

    @Test
    void projectionIsUpsertedAndReadBackByAccountAndByMember() {
        String account = id();
        String member = id();
        SavingsAccount state = openAccount(account, member, 5_000);
        ctx.transaction().executeWithoutResult(s -> projection.saveProjection(state));

        state.apply(new HoldPlacedEvent(
                account, member, id(), HoldType.DISBURSEMENT, MoneyCents.of(1_200), null, "LOAN", id(), T0));
        ctx.transaction().executeWithoutResult(s -> projection.saveProjection(state));

        AccountProjectionView byAccount = projection.findByAccountId(account).orElseThrow();
        assertThat(byAccount.balanceCents()).isEqualTo(5_000);
        assertThat(byAccount.heldCents()).isEqualTo(1_200);
        assertThat(byAccount.availableCents()).isEqualTo(3_800);
        assertThat(byAccount.status()).isEqualTo("ACTIVE");
        assertThat(byAccount.version()).isEqualTo(2);
        assertThat(projection.findByMemberId(member)).contains(byAccount);
        assertThat(projection.findByAccountId(id())).isEmpty();
    }

    @Test
    void theCurrentStateIsLoadedOnlyWhileItMatchesTheStream() {
        String account = id();
        String member = id();
        String holdId = id();
        HoldPort holds = ctx.bean(HoldPort.class);
        SavingsAccount state = openAccount(account, member, 5_000);
        AccountOpenedEvent opened =
                new AccountOpenedEvent(account, member, MoneyCents.of(5_000), "USD", T0, AccountStatus.ACTIVE);
        HoldPlacedEvent placed = new HoldPlacedEvent(
                account, member, holdId, HoldType.DISBURSEMENT, MoneyCents.of(1_200), null, "LOAN", id(), T0);
        state.apply(placed);
        ctx.transaction().executeWithoutResult(s -> {
            events.append(List.of(opened, placed));
            projection.saveProjection(state);
            holds.save(new Hold(holdId, account, HoldType.DISBURSEMENT, MoneyCents.of(1_200), null));
        });

        SavingsAccount loaded = projection.loadCurrent(account).orElseThrow();
        assertThat(loaded)
                .usingRecursiveComparison()
                .isEqualTo(new EventReplayRebuilder().rebuild(events.loadEvents(account)));

        // An event the projection has not applied yet: the stream has to be replayed
        ctx.transaction()
                .executeWithoutResult(s -> events.append(
                        List.of(new HoldReleasedEvent(account, member, holdId, MoneyCents.of(1_200), T0))));
        assertThat(projection.loadCurrent(account)).isEmpty();
    }

    @Test
    void oneAccountPerMemberIsEnforcedByTheDatabase() {
        String member = id();
        SavingsAccount first = openAccount(id(), member, 0);
        SavingsAccount second = openAccount(id(), member, 0);
        ctx.transaction().executeWithoutResult(s -> projection.saveProjection(first));

        assertThatThrownBy(() -> ctx.transaction().executeWithoutResult(s -> projection.saveProjection(second)))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void theDatabaseRefusesAProjectionThatBreaksTheBalanceInvariant() {
        String account = id();
        ctx.transaction().executeWithoutResult(s -> projection.saveProjection(openAccount(account, id(), 100)));

        assertThatThrownBy(() -> ctx.jdbc()
                        .sql("UPDATE savings_accounts SET available_cents = 7 WHERE account_id = :id")
                        .param("id", UUID.fromString(account))
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> ctx.jdbc()
                        .sql("UPDATE savings_accounts SET balance_cents = -1, available_cents = -1 "
                                + "WHERE account_id = :id")
                        .param("id", UUID.fromString(account))
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void lockForUpdateReportsWhetherTheAccountExists() {
        String account = id();
        ctx.transaction().executeWithoutResult(s -> projection.saveProjection(openAccount(account, id(), 0)));

        Boolean known = ctx.transaction().execute(s -> projection.lockForUpdate(account));
        Boolean unknown = ctx.transaction().execute(s -> projection.lockForUpdate(id()));

        assertThat(known).isTrue();
        assertThat(unknown).isFalse();
    }

    @Test
    void lockForUpdateMakesASecondWriterWaitUntilTheFirstCommits() throws Exception {
        String account = id();
        ctx.transaction().executeWithoutResult(s -> projection.saveProjection(openAccount(account, id(), 0)));
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.CountDownLatch holding = new java.util.concurrent.CountDownLatch(1);
            Future<Instant> first = pool.submit(() -> ctx.transaction().execute(s -> {
                projection.lockForUpdate(account);
                holding.countDown();
                sleep(600);
                return Instant.now();
            }));
            holding.await();
            Future<Instant> second = pool.submit(() -> ctx.transaction().execute(s -> {
                projection.lockForUpdate(account);
                return Instant.now();
            }));

            assertThat(second.get()).isAfterOrEqualTo(first.get());
        } finally {
            pool.shutdownNow();
        }
    }

    // ---- idempotency ----

    @Test
    void idempotencyRecordKeepsTheFirstResponseAndHidesExpiredOnes() {
        JdbcIdempotencyStoreAdapter store = ctx.bean(JdbcIdempotencyStoreAdapter.class);
        String key = id();
        Instant now = Instant.now();
        store.save(key, new IdempotencyRecord(key, "m", "MovementRecorded", "first", now));
        store.save(key, new IdempotencyRecord(key, "m", "MovementRecorded", "second", now));

        assertThat(store.exists(key)).isTrue();
        IdempotencyRecord stored = store.get(key).orElseThrow();
        assertThat(stored.serializedResponse()).isEqualTo("first");
        assertThat(stored.expiresAt())
                .isBetween(
                        now.plus(Duration.ofDays(7)).minusSeconds(2),
                        now.plus(Duration.ofDays(7)).plusSeconds(2));

        String expired = id();
        store.save(expired, new IdempotencyRecord(expired, "m", "T", "x", now.minusSeconds(100), now.minusSeconds(1)));
        assertThat(store.exists(expired)).isFalse();
        assertThat(store.get(expired)).isEmpty();
        assertThat(store.purgeExpired(now)).isGreaterThanOrEqualTo(1);
        assertThat(store.exists(key)).isTrue();
    }

    @Test
    void idempotencyKeysThatAreNotUuidsAreAccepted() {
        JdbcIdempotencyStoreAdapter store = ctx.bean(JdbcIdempotencyStoreAdapter.class);

        store.save("req-2026-12-01-0001", new IdempotencyRecord("req-2026-12-01-0001", "m", "T", "x", Instant.now()));

        assertThat(store.exists("req-2026-12-01-0001")).isTrue();
    }

    // ---- holds ----

    @Test
    void holdIsStoredReleasedOnceAndKeepsItsReleaseInstant() {
        HoldPort holds = ctx.bean(HoldPort.class);
        String account = id();
        ctx.transaction().executeWithoutResult(s -> projection.saveProjection(openAccount(account, id(), 9_000)));
        String holdId = id();
        Instant expires = T0.plusSeconds(3_600);
        Hold hold = new Hold(holdId, account, HoldType.DISBURSEMENT, MoneyCents.of(4_000), expires);

        holds.save(hold);
        assertThat(holds.findById(holdId)).contains(hold);

        holds.save(hold.markAsReleased());
        Hold released = holds.findById(holdId).orElseThrow();
        assertThat(released.released()).isTrue();
        Object firstRelease = ctx.jdbc()
                .sql("SELECT released_at FROM account_holds WHERE hold_id = :id")
                .param("id", UUID.fromString(holdId))
                .query((rs, n) -> rs.getTimestamp(1))
                .single();

        holds.save(hold.markAsReleased());
        Object secondRelease = ctx.jdbc()
                .sql("SELECT released_at FROM account_holds WHERE hold_id = :id")
                .param("id", UUID.fromString(holdId))
                .query((rs, n) -> rs.getTimestamp(1))
                .single();
        assertThat(secondRelease).isEqualTo(firstRelease);

        holds.delete(holdId);
        assertThat(holds.findById(holdId)).isEmpty();
    }

    // ---- eligibility replica ----

    @Test
    void eligibilityReplicaOnlyMovesForwardAndTracksTheHeartbeat() {
        // The heartbeat is a single shared row: start from an empty one
        ctx.jdbc().sql("DELETE FROM eligibility_heartbeat").update();
        EligibilityReplicaPort replica = ctx.bean(EligibilityReplicaPort.class);
        String member = id();
        assertThat(replica.readSnapshot(member)).isNull();
        assertThat(replica.lastHeartbeat(member)).isEmpty();

        assertThat(replica.upsert(new MemberEligibilitySnapshot(member, true, 3), T0))
                .isTrue();
        assertThat(replica.upsert(new MemberEligibilitySnapshot(member, false, 2), T0.plusSeconds(60)))
                .isFalse();
        assertThat(replica.readSnapshot(member)).isEqualTo(new MemberEligibilitySnapshot(member, true, 3));

        // a heartbeat repeats the version: it refreshes the instant but never moves it back
        assertThat(replica.upsert(new MemberEligibilitySnapshot(member, true, 3), T0.plusSeconds(120)))
                .isTrue();
        assertThat(replica.lastHeartbeat(member)).contains(T0.plusSeconds(120));
        assertThat(replica.upsert(new MemberEligibilitySnapshot(member, true, 3), T0.plusSeconds(30)))
                .isTrue();
        assertThat(replica.lastHeartbeat(member)).contains(T0.plusSeconds(120));

        assertThat(replica.upsert(new MemberEligibilitySnapshot(member, false, 4), T0.plusSeconds(130)))
                .isTrue();
        assertThat(replica.readSnapshot(member).canTransact()).isFalse();
    }

    @Test
    void aHeartbeatWithAnOlderWatermarkNeverOverwritesANewerOne() {
        ctx.jdbc().sql("DELETE FROM eligibility_heartbeat").update();
        EligibilityReplicaPort replica = ctx.bean(EligibilityReplicaPort.class);
        String member = id();
        Instant base = Instant.parse("2040-01-01T00:00:00Z");
        replica.upsert(new MemberEligibilitySnapshot(member, true, 1), base);

        assertThat(replica.refreshHeartbeat(base.plusSeconds(60), base.plusSeconds(100)))
                .isTrue();
        assertThat(replica.lastHeartbeat(member)).contains(base.plusSeconds(100));

        // Delivered late: its watermark is older, so the stream state stays as it was
        assertThat(replica.refreshHeartbeat(base.plusSeconds(30), base.plusSeconds(900)))
                .isFalse();
        assertThat(replica.lastHeartbeat(member)).contains(base.plusSeconds(100));

        // The same watermark repeated refreshes the time; a newer one moves forward
        assertThat(replica.refreshHeartbeat(base.plusSeconds(60), base.plusSeconds(160)))
                .isTrue();
        assertThat(replica.refreshHeartbeat(base.plusSeconds(120), base.plusSeconds(220)))
                .isTrue();
        assertThat(replica.lastHeartbeat(member)).contains(base.plusSeconds(220));
    }

    // ---- closing snapshots / settlement position ----

    @Test
    void closingSnapshotIsWrittenOncePerBusinessDate() {
        ClosingSnapshotPort snapshots = ctx.bean(ClosingSnapshotPort.class);
        String account = id();
        ctx.transaction()
                .executeWithoutResult(
                        s -> ctx.bean(AccountProjectionPort.class).saveProjection(openAccount(account, id(), 8_000)));
        BusinessDate dec1 = new BusinessDate(java.time.LocalDate.parse("2026-12-01"));
        Instant cutoff = dec1.endOfDayCutoff();

        // The first snapshot of a date wins; a second one is refused and changes nothing
        assertThat(snapshots.save(new ClosingSnapshotView(account, dec1.date(), 8_000, 1_000, "USD", cutoff)))
                .isTrue();
        assertThat(snapshots.save(new ClosingSnapshotView(account, dec1.date(), 8_500, 0, "USD", cutoff)))
                .isFalse();

        ClosingSnapshotView read = snapshots
                .findLatestOnOrBefore(account, java.time.LocalDate.parse("2026-12-03"))
                .orElseThrow();
        assertThat(read.balanceCents()).isEqualTo(8_000);
        assertThat(read.heldCents()).isEqualTo(1_000);
        assertThat(read.availableCents()).isEqualTo(7_000);
        assertThat(read.closedAt()).isEqualTo(cutoff);
        assertThat(snapshots.findLatestOnOrBefore(account, java.time.LocalDate.parse("2026-11-30")))
                .isEmpty();
    }

    @Test
    void snapshotsArePagedByDateWithACursor() {
        ClosingSnapshotPort snapshots = ctx.bean(ClosingSnapshotPort.class);
        String account = id();
        ctx.transaction()
                .executeWithoutResult(
                        s -> ctx.bean(AccountProjectionPort.class).saveProjection(openAccount(account, id(), 100)));
        for (int day = 1; day <= 5; day++) {
            java.time.LocalDate date = java.time.LocalDate.parse("2026-12-0" + day);
            snapshots.save(new ClosingSnapshotView(
                    account, date, day * 100L, 0, "USD", new BusinessDate(date).endOfDayCutoff()));
        }
        java.time.LocalDate from = java.time.LocalDate.parse("2026-12-01");
        java.time.LocalDate to = java.time.LocalDate.parse("2026-12-05");

        List<ClosingSnapshotView> first = snapshots.find(account, from, to, null, 2);
        List<ClosingSnapshotView> second =
                snapshots.find(account, from, to, first.get(1).businessDate(), 2);

        assertThat(first).extracting(ClosingSnapshotView::balanceCents).containsExactly(100L, 200L);
        assertThat(second).extracting(ClosingSnapshotView::balanceCents).containsExactly(300L, 400L);
    }

    @Test
    void closingBalancesOfADateCarryTheOwnerAndReportWhatIsMissing() {
        ClosingSnapshotPort snapshots = ctx.bean(ClosingSnapshotPort.class);
        String account = id();
        String member = id();
        ctx.transaction()
                .executeWithoutResult(
                        s -> ctx.bean(AccountProjectionPort.class).saveProjection(openAccount(account, member, 500)));
        // A date no other test writes; the accounts were opened before this cut-off
        java.time.LocalDate date = java.time.LocalDate.parse("2030-01-15");
        Instant cutoff = new BusinessDate(date).endOfDayCutoff();

        assertThat(snapshots.hasMissing(date, cutoff)).isTrue();
        snapshots.save(new ClosingSnapshotView(account, date, 500, 0, "USD", cutoff));

        assertThat(snapshots.findByDate(date, null, 10)).singleElement().satisfies(found -> {
            assertThat(found.memberId()).isEqualTo(member);
            assertThat(found.snapshot().balanceCents()).isEqualTo(500);
        });
        assertThat(snapshots.findByDate(date, account, 10)).isEmpty();
    }

    // ---- revoked sessions / processed events ----

    @Test
    void revokedSessionStopsBeingRevokedWhenItsTokenExpires() {
        JdbcRevokedSessionAdapter sessions = ctx.bean(JdbcRevokedSessionAdapter.class);
        String live = id();
        String stale = id();

        sessions.save(live, Instant.now().plusSeconds(600));
        sessions.save(stale, Instant.now().minusSeconds(1));

        assertThat(sessions.isRevoked(live)).isTrue();
        assertThat(sessions.isRevoked(stale)).isFalse();
        assertThat(sessions.isRevoked(id())).isFalse();
        assertThat(sessions.purgeExpired(Instant.now())).isGreaterThanOrEqualTo(1);
        assertThat(ctx.bean(RevokedSessionPort.class).isRevoked(live)).isTrue();
    }

    @Test
    void revokingAllSessionsOfASubjectOnlyAffectsTokensIssuedBeforeIt() {
        RevokedSessionPort sessions = ctx.bean(RevokedSessionPort.class);
        String subject = "subject-" + id();
        Instant revokedAt = Instant.now().minusSeconds(30);

        sessions.saveSubject(subject, revokedAt, Instant.now().plusSeconds(600));

        assertThat(sessions.isSubjectRevoked(subject, revokedAt.minusSeconds(60)))
                .isTrue();
        // A new sign-in after the revocation produces a valid token
        assertThat(sessions.isSubjectRevoked(subject, revokedAt.plusSeconds(5))).isFalse();
        assertThat(sessions.isSubjectRevoked("other-" + id(), revokedAt.minusSeconds(60)))
                .isFalse();
        assertThat(sessions.isRevoked(null, subject, revokedAt.minusSeconds(60)))
                .isTrue();
        assertThat(sessions.isRevoked(null, null, null)).isFalse();
    }

    @Test
    void aConsumedEventIsProcessedExactlyOnceEvenUnderConcurrency() throws Exception {
        ProcessedEventPort processed = ctx.bean(ProcessedEventPort.class);
        String eventId = id();
        ExecutorService pool = Executors.newFixedThreadPool(12);
        try {
            List<Callable<Boolean>> tasks = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                tasks.add(() -> processed.markProcessed(eventId));
            }
            long winners = pool.invokeAll(tasks).stream()
                    .filter(f -> {
                        try {
                            return f.get();
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                    })
                    .count();
            assertThat(winners).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    // ---- statement queries ----

    @Test
    void statementReadsMovementsOfThePeriodWithOpeningBalanceAndPaging() {
        StatementQueryPort statement = ctx.bean(StatementQueryPort.class);
        String account = id();
        String member = id();
        List<DomainEvent> stream = List.of(
                new AccountOpenedEvent(account, member, MoneyCents.of(0), "USD", T0, AccountStatus.ACTIVE),
                new AccountCreditedEvent(
                        account, member, MoneyCents.of(10_000), "USD", "DEPOSIT", id(), T0.plusSeconds(10)),
                new AccountDebitedEvent(
                        account, member, MoneyCents.of(3_000), "USD", "WITHDRAWAL", id(), T0.plusSeconds(20)),
                new InterestCreditedEvent(account, member, MoneyCents.of(45), "USD", T0.plusSeconds(30)),
                new AccountCreditedEvent(
                        account, member, MoneyCents.of(500), "USD", "LATER", id(), T0.plusSeconds(86_400)));
        ctx.transaction().executeWithoutResult(s -> events.append(stream));

        Instant from = T0.plusSeconds(15);
        Instant to = T0.plusSeconds(3_600);

        assertThat(statement.balanceBefore(account, from)).isEqualTo(10_000);
        assertThat(statement.balanceBefore(account, to)).isEqualTo(7_045);
        List<StatementEntry> movements = statement.findMovements(account, from, to, 0, 10);
        assertThat(movements).extracting(StatementEntry::type).containsExactly("DEBIT", "INTEREST");
        assertThat(movements).extracting(StatementEntry::signedAmountCents).containsExactly(-3_000L, 45L);
        assertThat(movements).extracting(StatementEntry::descriptionCode).containsExactly("WITHDRAWAL", null);
        assertThat(statement.findMovements(account, from, to, 1, 1))
                .singleElement()
                .satisfies(m -> assertThat(m.type()).isEqualTo("INTEREST"));
        assertThat(statement.findMovements(account, from, to, 2, 10)).isEmpty();
        // opening balance + movements of the period = closing balance, to the cent
        assertThat(statement.balanceBefore(account, from)
                        + movements.stream()
                                .mapToLong(StatementEntry::signedAmountCents)
                                .sum())
                .isEqualTo(statement.balanceBefore(account, to));
    }

    @Test
    void statementQueryUsesTheStatementIndex() {
        String account = id();
        ctx.jdbc().sql("""
                        INSERT INTO savings_account_events
                            (event_id, account_id, sequence_number, event_type, payload_json, occurred_at,
                             business_date, correlation_id)
                        SELECT gen_random_uuid(), :id, n, 'AccountCredited',
                               jsonb_build_object('amount_cents', 100, 'descriptionCode', 'D'),
                               TIMESTAMPTZ '2026-01-01 00:00:00+00' + (n || ' minutes')::interval,
                               DATE '2026-01-01', 'c'
                        FROM generate_series(1, 20000) AS n
                        """).param("id", UUID.fromString(account)).update();
        ctx.jdbc().sql("ANALYZE savings_account_events").update();

        List<String> plan = ctx.jdbc()
                .sql("""
                        EXPLAIN SELECT event_id, sequence_number, occurred_at FROM savings_account_events
                        WHERE account_id = :id AND occurred_at >= TIMESTAMPTZ '2026-01-02 00:00:00+00'
                          AND occurred_at < TIMESTAMPTZ '2026-01-03 00:00:00+00'
                        ORDER BY occurred_at, sequence_number LIMIT 50
                        """)
                .param("id", UUID.fromString(account))
                .query(String.class)
                .list();

        assertThat(String.join("\n", plan)).contains("idx_savings_account_events_statement");
        Optional<StatementEntry> any = ctx
                .bean(StatementQueryPort.class)
                .findMovements(
                        account, Instant.parse("2026-01-02T00:00:00Z"), Instant.parse("2026-01-03T00:00:00Z"), 0, 50)
                .stream()
                .findFirst();
        assertThat(any).isPresent();
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---- total deposits control and regulatory parameters ----

    @Test
    void totalDepositsControlAccumulatesSignedDeltasUnderItsLock() {
        TotalDepositsControlPort control = ctx.bean(TotalDepositsControlPort.class);
        long before = control.totalCents();

        long locked = ctx.transaction().execute(s -> {
            long total = control.lockAndGetTotalCents();
            control.add(700);
            control.add(-200);
            return total;
        });

        assertThat(locked).isEqualTo(before);
        assertThat(control.totalCents()).isEqualTo(before + 500);
        ctx.transaction().executeWithoutResult(s -> control.add(-500));
    }

    @Test
    void theNewestRegulatoryParametersAreRead() {
        RegulatoryParameterSet current = ctx.bean(RegulatoryParameterPort.class).current();

        assertThat(current.resuThresholdCents()).isEqualTo(1_000_000);
        assertThat(current.depositCapPercent()).isEqualTo(5);
    }

    @Test
    void theSumOfBalancesIsReadFromTheProjection() {
        String account = id();
        SavingsAccount state = openAccount(account, id(), 3_000);
        long before = projection.sumBalanceCents();
        ctx.transaction().executeWithoutResult(s -> projection.saveProjection(state));

        assertThat(projection.sumBalanceCents()).isEqualTo(before + 3_000);
    }
}

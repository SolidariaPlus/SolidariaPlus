package com.solidaria.savings.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.TotalDepositsControlPort;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import com.solidaria.savings.support.SavingsTestContext;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

/**
 * RF-03-11 / ADR-008: parallel writers of one account are serialized by the row lock of the projection.
 * Real PostgreSQL, real adapters, real use cases and real transactions.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ConcurrentDebitIntegrationTest {

    private static final int THREADS = 20;

    private SavingsTestContext ctx;
    private OpenSavingsAccountUseCase open;
    private CreditAccountUseCase credit;
    private DebitAccountUseCase debit;

    @BeforeAll
    void start() {
        ctx = SavingsTestContext.start();
        open = ctx.bean(OpenSavingsAccountUseCase.class);
        credit = ctx.bean(CreditAccountUseCase.class);
        debit = ctx.bean(DebitAccountUseCase.class);
    }

    @AfterAll
    void stop() {
        ctx.close();
    }

    private record Account(String accountId, String memberId) {}

    private Account openWithBalance(long cents) {
        String memberId = UUID.randomUUID().toString();
        Account account = new Account(OpenSavingsAccountUseCase.accountIdOf(memberId), memberId);
        open.execute(new OpenSavingsAccountUseCase.OpenAccountCommand(key(), memberId, "USD", Instant.now()));
        // A debit fails closed without a fresh eligibility record
        ctx.bean(com.solidaria.savings.application.port.output.EligibilityReplicaPort.class)
                .upsert(new com.solidaria.savings.domain.MemberEligibilitySnapshot(memberId, true, 1), Instant.now());
        if (cents > 0) {
            credit.execute(new CreditAccountUseCase.CreditAccountCommand(
                    key(),
                    account.accountId(),
                    account.memberId(),
                    MoneyCents.of(cents),
                    "USD",
                    "SEED",
                    Instant.now()));
        }
        return account;
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    private DebitAccountUseCase.DebitAccountCommand debitOf(Account account, long cents, String idempotencyKey) {
        return new DebitAccountUseCase.DebitAccountCommand(
                idempotencyKey,
                account.accountId(),
                account.memberId(),
                MoneyCents.of(cents),
                "USD",
                "WITHDRAWAL",
                Instant.now());
    }

    /** Runs the tasks at the same instant on {@code THREADS} threads and returns the results (or the exception). */
    private <T> List<Object> runTogether(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<Object>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    try {
                        return task.call();
                    } catch (Exception e) {
                        return e;
                    }
                }));
            }
            ready.await();
            go.countDown();
            List<Object> results = new ArrayList<>();
            for (Future<Object> future : futures) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void twentyParallelDebitsLoseNoUpdateAndLeaveTheExactBalance() throws Exception {
        Account account = openWithBalance(100_000);
        List<Callable<DebitAccountUseCase.DebitAccountResult>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            tasks.add(() -> debit.execute(debitOf(account, 1_500, key())));
        }

        List<Object> results = runTogether(tasks);

        assertThat(results)
                .allSatisfy(result -> assertThat(result)
                        .isInstanceOfSatisfying(
                                DebitAccountUseCase.DebitAccountResult.class,
                                r -> assertThat(r.status()).isEqualTo("DEBITED")));
        AccountProjectionView view = ctx.bean(AccountProjectionPort.class)
                .findByAccountId(account.accountId())
                .orElseThrow();
        assertThat(view.balanceCents()).isEqualTo(100_000 - THREADS * 1_500L);
        assertThat(view.availableCents()).isEqualTo(70_000);
        assertConsistentWithTheEventStream(account, 2 + THREADS);
    }

    @Test
    void parallelDebitsNeverOverdrawTheAccount() throws Exception {
        Account account = openWithBalance(25_000);
        List<Callable<DebitAccountUseCase.DebitAccountResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            tasks.add(() -> debit.execute(debitOf(account, 1_000, key())));
        }

        List<Object> results = runTogether(tasks);

        long accepted = results.stream()
                .filter(DebitAccountUseCase.DebitAccountResult.class::isInstance)
                .count();
        long rejected = results.stream().filter(Exception.class::isInstance).count();
        assertThat(accepted).isEqualTo(25);
        assertThat(rejected).isEqualTo(15);
        AccountProjectionView view = ctx.bean(AccountProjectionPort.class)
                .findByAccountId(account.accountId())
                .orElseThrow();
        assertThat(view.balanceCents()).isZero();
        assertConsistentWithTheEventStream(account, 2 + 25);
    }

    @Test
    void parallelRetriesOfTheSameIdempotencyKeyDebitOnlyOnce() throws Exception {
        Account account = openWithBalance(10_000);
        String idempotencyKey = key();
        List<Callable<DebitAccountUseCase.DebitAccountResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> debit.execute(debitOf(account, 4_000, idempotencyKey)));
        }

        List<Object> results = runTogether(tasks);

        // Every retry gets the stored first response, so all ten answers are the same single movement
        List<DebitAccountUseCase.DebitAccountResult> answers = results.stream()
                .map(r -> (DebitAccountUseCase.DebitAccountResult) r)
                .toList();
        assertThat(answers).allSatisfy(a -> assertThat(a.status()).isEqualTo("DEBITED"));
        assertThat(answers.stream()
                        .map(DebitAccountUseCase.DebitAccountResult::movementId)
                        .distinct())
                .hasSize(1);
        assertThat(ctx.bean(AccountProjectionPort.class)
                        .findByAccountId(account.accountId())
                        .orElseThrow()
                        .balanceCents())
                .isEqualTo(6_000);
    }

    @Test
    void controlTotalFollowsEveryCreditAndDebit() throws Exception {
        TotalDepositsControlPort control = ctx.bean(TotalDepositsControlPort.class);
        long before = control.currentTotal().cents();
        Account account = openWithBalance(50_000);
        List<Callable<DebitAccountUseCase.DebitAccountResult>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            tasks.add(() -> debit.execute(debitOf(account, 500, key())));
        }

        runTogether(tasks);

        assertThat(control.currentTotal().cents() - before).isEqualTo(50_000 - THREADS * 500L);
        // RNF-03-05: the sum of every balance equals the control total
        assertThat(ctx.bean(AccountProjectionPort.class).sumBalanceCents())
                .isEqualTo(control.currentTotal().cents());
    }

    /** Sequences are 1..n without gaps or repeats, and replaying the stream gives the stored projection. */
    private void assertConsistentWithTheEventStream(Account account, int expectedEvents) {
        List<Long> sequences = ctx.jdbc()
                .sql("SELECT sequence_number FROM savings_account_events WHERE account_id = :id ORDER BY 1")
                .param("id", UUID.fromString(account.accountId()))
                .query(Long.class)
                .list();
        assertThat(sequences).hasSize(expectedEvents);
        for (int i = 0; i < sequences.size(); i++) {
            assertThat(sequences.get(i)).isEqualTo(i + 1L);
        }
        SavingsAccount replayed = new EventReplayRebuilder()
                .rebuild(ctx.bean(AccountEventStorePort.class).loadEvents(account.accountId()));
        AccountProjectionView view = ctx.bean(AccountProjectionPort.class)
                .findByAccountId(account.accountId())
                .orElseThrow();
        assertThat(replayed.getBalanceCents().cents()).isEqualTo(view.balanceCents());
        assertThat(replayed.getHeldCents().cents()).isEqualTo(view.heldCents());
        assertThat(replayed.getAvailableCents().cents()).isEqualTo(view.availableCents());
        assertThat(replayed.getVersion()).isEqualTo(view.version());
    }
}

package com.solidaria.savings.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.command.ApplyInterestCreditUseCase;
import com.solidaria.savings.application.command.CreditAccountUseCase;
import com.solidaria.savings.application.command.DebitAccountUseCase;
import com.solidaria.savings.application.command.OpenSavingsAccountUseCase;
import com.solidaria.savings.application.command.PlaceHoldUseCase;
import com.solidaria.savings.application.command.RebuildAccountUseCase;
import com.solidaria.savings.application.command.ReleaseHoldUseCase;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.EligibilityReplicaPort;
import com.solidaria.savings.application.port.output.RegulatoryParameterPort;
import com.solidaria.savings.application.port.output.TotalDepositsControlPort;
import com.solidaria.savings.application.query.GetAccountStatementUseCase;
import com.solidaria.savings.domain.BusinessDate;
import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MemberEligibilitySnapshot;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.RegulatoryParameterSet;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.service.EligibilityPolicy;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import com.solidaria.savings.support.SavingsTestContext;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

/**
 * Backend end-to-end lifecycle of a savings account through the real use cases, adapters and PostgreSQL schema:
 * provisioning, movements, holds, interest, statement, snapshot, replay and reconciliation parity.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SavingsLifecycleIntegrationTest {

    private static final Instant T0 = Instant.parse("2026-12-01T15:00:00Z");

    private SavingsTestContext ctx;
    private OpenSavingsAccountUseCase open;
    private CreditAccountUseCase credit;
    private DebitAccountUseCase debit;
    private PlaceHoldUseCase placeHold;
    private ReleaseHoldUseCase releaseHold;
    private ApplyInterestCreditUseCase interest;
    private AccountProjectionPort projection;

    @BeforeAll
    void start() {
        ctx = SavingsTestContext.start();
        open = ctx.bean(OpenSavingsAccountUseCase.class);
        credit = ctx.bean(CreditAccountUseCase.class);
        debit = ctx.bean(DebitAccountUseCase.class);
        placeHold = ctx.bean(PlaceHoldUseCase.class);
        releaseHold = ctx.bean(ReleaseHoldUseCase.class);
        interest = ctx.bean(ApplyInterestCreditUseCase.class);
        projection = ctx.bean(AccountProjectionPort.class);
    }

    @AfterAll
    void stop() {
        ctx.close();
    }

    private record Member(String accountId, String memberId) {}

    private static String key() {
        return UUID.randomUUID().toString();
    }

    private Member openAccount() {
        String memberId = key();
        Member member = new Member(OpenSavingsAccountUseCase.accountIdOf(memberId), memberId);
        OpenSavingsAccountUseCase.OpenAccountResult result =
                open.execute(new OpenSavingsAccountUseCase.OpenAccountCommand(key(), memberId, "USD", T0));
        assertThat(result.status()).isEqualTo("ACTIVE");
        assertThat(result.accountId()).isEqualTo(member.accountId());
        // Debits fail closed without a fresh eligibility record
        ctx.bean(EligibilityReplicaPort.class).upsert(new MemberEligibilitySnapshot(memberId, true, 1), Instant.now());
        return member;
    }

    private void credit(Member m, long cents, Instant at) {
        credit.execute(new CreditAccountUseCase.CreditAccountCommand(
                key(), m.accountId(), m.memberId(), MoneyCents.of(cents), "USD", "DEPOSIT", at));
    }

    private AccountProjectionView view(Member m) {
        return projection.findByAccountId(m.accountId()).orElseThrow();
    }

    private long outboxCount(Member m, String type) {
        return ctx.jdbc()
                .sql("SELECT COUNT(*) FROM outbox_events WHERE event_type = :t AND event_key = :k")
                .param("t", type)
                .param("k", m.accountId())
                .query(Long.class)
                .single();
    }

    @Test
    void opensExactlyOneAccountWithZeroBalancesAndStagesAccountOpened() {
        Member m = openAccount();

        AccountProjectionView opened = view(m);
        assertThat(opened.status()).isEqualTo("ACTIVE");
        assertThat(opened.balanceCents()).isZero();
        assertThat(opened.heldCents()).isZero();
        assertThat(opened.availableCents()).isZero();
        assertThat(outboxCount(m, "AccountOpened")).isEqualTo(1);
    }

    @Test
    void aDuplicateOpenRequestIsIgnoredAndASecondAccountForTheMemberIsRefused() {
        String memberId = key();
        Member m = new Member(OpenSavingsAccountUseCase.accountIdOf(memberId), memberId);
        OpenSavingsAccountUseCase.OpenAccountCommand command =
                new OpenSavingsAccountUseCase.OpenAccountCommand(key(), memberId, "USD", T0);
        assertThat(open.execute(command).status()).isEqualTo("ACTIVE");

        assertThat(open.execute(command).status()).isEqualTo("DUPLICATE");
        assertThat(outboxCount(m, "AccountOpened")).isEqualTo(1);

        // RN-02-01: another event for the same member opens nothing
        assertThat(open.execute(new OpenSavingsAccountUseCase.OpenAccountCommand(key(), memberId, "USD", T0))
                        .message())
                .contains("already");
        assertThat(outboxCount(m, "AccountOpened")).isEqualTo(1);
        assertThat(projection.findByMemberId(memberId)).isPresent();
    }

    @Test
    void movementsHoldsAndInterestKeepTheBalanceInvariantToTheCent() {
        Member m = openAccount();
        credit(m, 10_000, T0.plusSeconds(10));
        debit.execute(new DebitAccountUseCase.DebitAccountCommand(
                key(), m.accountId(), m.memberId(), MoneyCents.of(2_500), "USD", "WITHDRAWAL", T0.plusSeconds(20)));
        String holdId = key();
        placeHold.execute(new PlaceHoldUseCase.PlaceHoldCommand(
                key(),
                m.accountId(),
                m.memberId(),
                holdId,
                HoldType.DISBURSEMENT,
                MoneyCents.of(3_000),
                T0.plusSeconds(86_400),
                "LOAN",
                T0.plusSeconds(30)));

        AccountProjectionView held = view(m);
        assertThat(held.balanceCents()).isEqualTo(7_500);
        assertThat(held.heldCents()).isEqualTo(3_000);
        assertThat(held.availableCents()).isEqualTo(4_500);

        // a hold restricts what can be spent without touching the balance
        assertThatThrownBy(() -> debit.execute(new DebitAccountUseCase.DebitAccountCommand(
                        key(),
                        m.accountId(),
                        m.memberId(),
                        MoneyCents.of(5_000),
                        "USD",
                        "TOO_MUCH",
                        T0.plusSeconds(40))))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(SavingsApplicationException.Kind.INSUFFICIENT_FUNDS));
        assertThat(view(m).balanceCents()).isEqualTo(7_500);

        String releaseKey = key();
        ReleaseHoldUseCase.ReleaseHoldCommand release = new ReleaseHoldUseCase.ReleaseHoldCommand(
                releaseKey, m.accountId(), m.memberId(), holdId, T0.plusSeconds(50));
        assertThat(releaseHold.execute(release).message()).isEqualTo("Hold released successfully");
        // releasing twice, with the same key or a new one, never frees the money twice
        assertThat(releaseHold.execute(release).message()).isEqualTo("Hold released successfully");
        assertThat(releaseHold
                        .execute(new ReleaseHoldUseCase.ReleaseHoldCommand(
                                key(), m.accountId(), m.memberId(), holdId, T0.plusSeconds(60)))
                        .message())
                .isEqualTo("Hold was already released");

        String interestCommand = key();
        ApplyInterestCreditUseCase.ApplyInterestCommand credited = new ApplyInterestCreditUseCase.ApplyInterestCommand(
                interestCommand, m.accountId(), m.memberId(), MoneyCents.of(125), "USD", T0.plusSeconds(70));
        assertThat(interest.execute(credited).status()).isEqualTo("INTEREST_APPLIED");
        // a repeated command id is answered with the first response and credits nothing
        assertThat(interest.execute(credited).status()).isEqualTo("INTEREST_APPLIED");

        AccountProjectionView end = view(m);
        assertThat(end.balanceCents()).isEqualTo(7_625);
        assertThat(end.heldCents()).isZero();
        assertThat(end.availableCents()).isEqualTo(end.balanceCents() - end.heldCents());
        assertThat(ctx.jdbc()
                        .sql("SELECT status FROM account_holds WHERE hold_id = :id")
                        .param("id", UUID.fromString(holdId))
                        .query(String.class)
                        .single())
                .isEqualTo("RELEASED");
    }

    @Test
    void replayRebuildsACorruptedProjectionToTheExactCent() {
        Member m = openAccount();
        credit(m, 12_345, T0.plusSeconds(10));
        debit.execute(new DebitAccountUseCase.DebitAccountCommand(
                key(), m.accountId(), m.memberId(), MoneyCents.of(2_345), "USD", "WITHDRAWAL", T0.plusSeconds(20)));
        AccountProjectionView before = view(m);
        assertThat(before.balanceCents()).isEqualTo(10_000);
        ctx.jdbc()
                .sql("UPDATE savings_accounts SET balance_cents = 999, available_cents = 999, version = 0 "
                        + "WHERE account_id = :id")
                .param("id", UUID.fromString(m.accountId()))
                .update();

        RebuildAccountUseCase.RebuildAccountResult result = ctx.bean(RebuildAccountUseCase.class)
                .execute(new RebuildAccountUseCase.RebuildAccountCommand(m.accountId()));

        assertThat(result.rebuilt()).isTrue();
        AccountProjectionView after = view(m);
        assertThat(after.balanceCents()).isEqualTo(before.balanceCents());
        assertThat(after.availableCents()).isEqualTo(before.availableCents());
        assertThat(after.heldCents()).isEqualTo(before.heldCents());
        assertThat(after.version()).isEqualTo(before.version());
        SavingsAccount replayed = new EventReplayRebuilder()
                .rebuild(ctx.bean(AccountEventStorePort.class).loadEvents(m.accountId()));
        assertThat(replayed.getBalanceCents().cents()).isEqualTo(after.balanceCents());
    }

    @Test
    void theStatementShowsOpeningClosingMovementsAndTheStatutoryDisclosures() {
        Member m = openAccount();
        Instant periodStart = Instant.parse("2026-12-02T05:00:00Z");
        credit(m, 5_000, periodStart.minusSeconds(3_600));
        credit(m, 700, periodStart.plusSeconds(60));
        debit.execute(new DebitAccountUseCase.DebitAccountCommand(
                key(), m.accountId(), m.memberId(), MoneyCents.of(200), "USD", "FEE", periodStart.plusSeconds(120)));
        Instant periodEnd = periodStart.plusSeconds(86_400);

        GetAccountStatementUseCase.AccountStatementDto statement = ctx.bean(GetAccountStatementUseCase.class)
                .execute(new GetAccountStatementUseCase.GetAccountStatementQuery(
                        m.accountId(), periodStart, periodEnd, 0, 50));

        assertThat(statement.openingBalance().minorUnits()).isEqualTo(5_000);
        assertThat(statement.closingBalance().minorUnits()).isEqualTo(5_500);
        assertThat(statement.movements())
                .extracting(GetAccountStatementUseCase.MovementDto::type)
                .containsExactly("CREDIT", "DEBIT");
        assertThat(statement.movements().stream()
                        .mapToLong(mv -> mv.amount().minorUnits())
                        .sum())
                .isEqualTo(500);
        assertThat(statement.availableBalance().minorUnits()).isEqualTo(5_500);
        assertThat(statement.rn0215Disclosure().required()).isTrue();
        assertThat(statement.n09Disclosure().code()).isEqualTo("N-09");
        assertThat(statement.n11Disclosure().code()).isEqualTo("N-11");
    }

    @Test
    void creditsAndDebitsStageMovementRecordedAndAuditRecordInTheSameTransaction() {
        Member m = openAccount();
        credit(m, 1_000, T0.plusSeconds(5));

        assertThat(outboxCount(m, "MovementRecorded")).isEqualTo(1);
        assertThat(ctx.jdbc()
                        .sql("SELECT COUNT(*) FROM outbox_events WHERE event_type = 'AuditRecord' AND event_key = :k")
                        .param("k", m.accountId())
                        .query(Long.class)
                        .single())
                .isEqualTo(2); // ACCOUNT_OPENED and ACCOUNT_CREDITED
    }

    @Test
    void theDailyClosingSnapshotIsCutAtTheGuayaquilMidnightAndReconciles() {
        Member m = openAccount();
        // 04:59:59.999Z is the last millisecond of Dec 1 in Guayaquil; 05:00:00Z already belongs to Dec 2
        credit(m, 4_000, Instant.parse("2026-12-02T04:59:59.999Z"));
        credit(m, 1_000, Instant.parse("2026-12-02T05:00:00Z"));
        BusinessDate dec1 = new BusinessDate(LocalDate.parse("2026-12-01"));
        Instant cutoff = dec1.endOfDayCutoff();
        assertThat(cutoff).isEqualTo(Instant.parse("2026-12-02T04:59:59.999Z"));

        var batch = ctx.bean(com.solidaria.savings.application.batch.GenerateClosingBalanceSnapshotUseCase.class);
        var command =
                new com.solidaria.savings.application.batch.GenerateClosingBalanceSnapshotUseCase
                        .GenerateSnapshotCommand(dec1);
        assertThat(batch.execute(command).snapshotsGenerated()).isPositive();
        // A second run, for example after a crash, adds nothing
        assertThat(batch.execute(command).snapshotsGenerated()).isZero();

        long snapshot = ctx.jdbc()
                .sql("SELECT balance_cents FROM closing_balance_snapshots "
                        + "WHERE account_id = :id AND business_date = DATE '2026-12-01'")
                .param("id", UUID.fromString(m.accountId()))
                .query(Long.class)
                .single();
        assertThat(snapshot).isEqualTo(4_000);
        assertThat(view(m).balanceCents()).isEqualTo(5_000);

        // RNF-03-05: SUM(balance_cents) == total_deposits_control
        assertThat(projection.sumBalanceCents())
                .isEqualTo(
                        ctx.bean(TotalDepositsControlPort.class).currentTotal().cents());
    }

    @Test
    void aStaleEligibilityHeartbeatBlocksDebitsButNeverDeposits() {
        EligibilityReplicaPort replica = ctx.bean(EligibilityReplicaPort.class);
        RegulatoryParameterSet parameters =
                ctx.bean(RegulatoryParameterPort.class).readCurrentParameters();
        EligibilityPolicy policy = ctx.bean(EligibilityPolicy.class);
        String member = key();
        Instant now = Instant.parse("2026-12-01T16:00:00Z");

        replica.upsert(new MemberEligibilitySnapshot(member, true, 1), now.minusSeconds(4 * 60));
        assertThat(policy.canDebit(
                        replica.readSnapshot(member),
                        replica.lastHeartbeat(member).orElseThrow(),
                        now,
                        parameters))
                .isTrue();

        replica.upsert(new MemberEligibilitySnapshot(member, true, 1), now.minusSeconds(4 * 60));
        Instant stale = now.plusSeconds(2 * 60); // the heartbeat is now 6 minutes old
        assertThat(policy.canDebit(
                        replica.readSnapshot(member),
                        replica.lastHeartbeat(member).orElseThrow(),
                        stale,
                        parameters))
                .isFalse();
        assertThat(policy.canDeposit()).isTrue();

        replica.upsert(new MemberEligibilitySnapshot(member, false, 2), now);
        assertThat(policy.canDebit(
                        replica.readSnapshot(member),
                        replica.lastHeartbeat(member).orElseThrow(),
                        now,
                        parameters))
                .isFalse();
    }

    @Test
    void severalAccountsReconcileAgainstTheControlTotal() {
        List<Member> members = List.of(openAccount(), openAccount(), openAccount());
        for (int i = 0; i < members.size(); i++) {
            credit(members.get(i), 1_000L * (i + 1), T0.plusSeconds(10));
        }
        debit.execute(new DebitAccountUseCase.DebitAccountCommand(
                key(),
                members.get(2).accountId(),
                members.get(2).memberId(),
                MoneyCents.of(333),
                "USD",
                "FEE",
                T0.plusSeconds(20)));

        assertThat(projection.sumBalanceCents())
                .isEqualTo(
                        ctx.bean(TotalDepositsControlPort.class).currentTotal().cents());
    }
}

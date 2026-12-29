package com.solidariaplus.tellertreasury.tellertransactions.application.command;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SavingsAccountPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SessionReplicaPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.UnitOfWorkPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.SessionCash;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionItems;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionOrigin;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionStatus;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/** Intent first: PENDING is committed before MS-03 is called (ADR-023). */
public final class CashOperationRecorder {

    record Request(
            UUID idempotencyKey, Subject teller, MemberId memberId, TransactionItems items, String authorizationNote) {}

    private record Intent(Transaction transaction, boolean created) {}

    private final UnitOfWorkPort unitOfWork;
    private final TransactionPort transactions;
    private final SessionReplicaPort sessions;
    private final SavingsAccountPort savings;
    private final TransactionSettlement settlement;
    private final Clock clock;

    public CashOperationRecorder(
            UnitOfWorkPort unitOfWork,
            TransactionPort transactions,
            SessionReplicaPort sessions,
            SavingsAccountPort savings,
            TransactionSettlement settlement,
            Clock clock) {
        this.unitOfWork = unitOfWork;
        this.transactions = transactions;
        this.sessions = sessions;
        this.savings = savings;
        this.settlement = settlement;
        this.clock = clock;
    }

    Transaction record(Request request, Consumer<TillSession> guard) {
        Intent intent = unitOfWork.execute(() -> intend(request, guard));
        // An unanswered operation is tried again: this request carries the user token the resolver lacks
        boolean unanswered = intent.transaction().status() == TransactionStatus.UNRESOLVED;
        if (!intent.created() && !unanswered) {
            return intent.transaction();
        }
        Optional<SavingsAccountPort.Outcome> answer = SavingsMovements.of(intent.transaction())
                .map(movement ->
                        intent.created() ? savings.record(movement) : SavingsMovements.resolve(savings, movement));
        Transaction settled = settlement.settle(intent.transaction().id(), answer);
        answer.ifPresent(CashOperationRecorder::reportRejection);
        return settled;
    }

    /** A repeated key returns what was already recorded (RF-08-05). */
    Optional<Transaction> replay(Request request) {
        Optional<Transaction> existing = transactions.findByIdempotencyKey(request.idempotencyKey());
        existing.ifPresent(t -> t.ensureSameRequest(request.memberId(), request.items()));
        return existing;
    }

    void check(Subject teller, Consumer<TillSession> guard) {
        unitOfWork.run(() -> guard.accept(openSession(teller)));
    }

    private Intent intend(Request request, Consumer<TillSession> guard) {
        Optional<Transaction> existing = replay(request);
        if (existing.isPresent()) {
            return new Intent(existing.get(), false);
        }
        TillSession session = openSession(request.teller());
        guard.accept(session);
        TransactionOrigin origin = new TransactionOrigin(
                session.id(),
                session.stationId(),
                request.teller(),
                request.memberId(),
                session.businessDate(),
                clock.instant());
        Transaction transaction = Transaction.pending(
                TransactionId.random(), request.idempotencyKey(), origin, request.items(), request.authorizationNote());
        transactions.save(transaction);
        return new Intent(transaction, true);
    }

    private TillSession openSession(Subject teller) {
        TillSession session = sessions.lockOpenByTeller(teller).orElseThrow(TillSession::notOpen);
        session.ensureOperableBy(teller);
        return session;
    }

    SessionCash cashOf(TillSession session) {
        return SessionCash.of(session.openingCash(), transactions.cashFlows(session.id()));
    }

    private static void reportRejection(SavingsAccountPort.Outcome outcome) {
        if (outcome instanceof SavingsAccountPort.Outcome.Rejected rejected) {
            DomainException.Code code = "INSUFFICIENT_FUNDS".equals(rejected.errorCode())
                    ? DomainException.Code.INSUFFICIENT_FUNDS
                    : DomainException.Code.MEMBER_NOT_ELIGIBLE;
            throw new DomainException(code, "The account service rejected the movement");
        }
    }
}

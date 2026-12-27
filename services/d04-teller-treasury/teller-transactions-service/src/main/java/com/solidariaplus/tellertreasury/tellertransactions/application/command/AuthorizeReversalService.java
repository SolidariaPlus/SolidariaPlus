package com.solidariaplus.tellertreasury.tellertransactions.application.command;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.AuthorizeReversalUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.AuditPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ReversalPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SessionReplicaPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.UnitOfWorkPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.CompensationStep;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.SessionCash;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Direction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionOrigin;
import java.time.Clock;
import java.util.UUID;

/** Second person (RF-08-11): records the compensating intent and starts the saga. */
public final class AuthorizeReversalService implements AuthorizeReversalUseCase {

    private final UnitOfWorkPort unitOfWork;
    private final TransactionPort transactions;
    private final ReversalPort reversals;
    private final SessionReplicaPort sessions;
    private final AuditPort audit;
    private final ReversalSaga saga;
    private final Clock clock;

    public AuthorizeReversalService(
            UnitOfWorkPort unitOfWork,
            TransactionPort transactions,
            ReversalPort reversals,
            SessionReplicaPort sessions,
            AuditPort audit,
            ReversalSaga saga,
            Clock clock) {
        this.unitOfWork = unitOfWork;
        this.transactions = transactions;
        this.reversals = reversals;
        this.sessions = sessions;
        this.audit = audit;
        this.saga = saga;
        this.clock = clock;
    }

    @Override
    public Reversal authorize(ReversalId reversalId, Subject authorizer) {
        unitOfWork.run(() -> start(reversalId, authorizer));
        return saga.advance(reversalId);
    }

    private void start(ReversalId reversalId, Subject authorizer) {
        Reversal reversal = reversals
                .lockById(reversalId)
                .orElseThrow(() -> new DomainException(DomainException.Code.NOT_FOUND, "Reversal not found"));
        reversal.authorize(authorizer, clock.instant());
        reversal.start();
        transactions.save(compensation(reversal));
        reversals.save(reversal);
        Transaction original = transactions.findById(reversal.transactionId()).orElseThrow();
        audit.record(new AuditPort.Entry(
                "REVERSAL_AUTHORIZED",
                original.origin().memberId(),
                authorizer.value(),
                "BOARD",
                "SUCCESS",
                clock.instant()));
        if (!reversal.steps().containsKey(CompensationStep.SAVINGS_MOVEMENT)) {
            saga.dispatchPayments(reversal);
        }
    }

    /** Booked in the open session of the requester, whose cash it reserves. */
    private Transaction compensation(Reversal reversal) {
        TillSession session = sessions.lockOpenByTeller(reversal.requester()).orElseThrow(TillSession::notOpen);
        TransactionId originalId = reversal.transactionId();
        Transaction original = transactions.lockById(originalId).orElseThrow();
        TransactionOrigin origin = new TransactionOrigin(
                session.id(),
                session.stationId(),
                reversal.requester(),
                original.origin().memberId(),
                session.businessDate(),
                clock.instant());
        Transaction compensation = Transaction.reversalOf(
                original, TransactionId.random(), reversal.id().value(), origin, () -> UUID.randomUUID());
        if (compensation.direction() == Direction.OUT) {
            SessionCash.of(session.openingCash(), transactions.findBySession(session.id()))
                    .ensureCanPayOut(compensation.total());
        }
        return compensation;
    }
}

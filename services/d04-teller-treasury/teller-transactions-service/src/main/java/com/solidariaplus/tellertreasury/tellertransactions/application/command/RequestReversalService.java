package com.solidariaplus.tellertreasury.tellertransactions.application.command;

import com.solidariaplus.tellertreasury.tellertransactions.application.TellerSettings;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RequestReversalUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.OutboxPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ReversalPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SessionReplicaPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.UnitOfWorkPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.event.DomainEvent;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.time.Clock;
import java.util.List;

public final class RequestReversalService implements RequestReversalUseCase {

    private final UnitOfWorkPort unitOfWork;
    private final TransactionPort transactions;
    private final ReversalPort reversals;
    private final SessionReplicaPort sessions;
    private final OutboxPort outbox;
    private final TellerSettings settings;
    private final Clock clock;

    public RequestReversalService(
            UnitOfWorkPort unitOfWork,
            TransactionPort transactions,
            ReversalPort reversals,
            SessionReplicaPort sessions,
            OutboxPort outbox,
            TellerSettings settings,
            Clock clock) {
        this.unitOfWork = unitOfWork;
        this.transactions = transactions;
        this.reversals = reversals;
        this.sessions = sessions;
        this.outbox = outbox;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public Reversal request(TransactionId transactionId, String reason, Subject teller) {
        return unitOfWork.execute(() -> {
            sessions.lockOpenByTeller(teller).orElseThrow(TillSession::notOpen);
            Transaction original = transactions
                    .lockById(transactionId)
                    .orElseThrow(() -> new DomainException(DomainException.Code.NOT_FOUND, "Transaction not found"));
            if (reversals.findByTransaction(transactionId).isPresent()) {
                throw new DomainException(
                        DomainException.Code.CONCURRENT_MODIFICATION, "A reversal was already requested");
            }
            Reversal reversal = Reversal.request(
                    ReversalId.random(), original, reason, teller, settings.reversal(), clock.instant());
            reversals.save(reversal);
            // The push dispatcher alerts the Board from this event
            outbox.publish(List.of(new DomainEvent.AuthorizationRequested(
                    reversal, teller, original.total().value())));
            return reversal;
        });
    }
}

package com.solidariaplus.tellertreasury.tellertransactions.application.command;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ApplyReversalReplyUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ProcessedEventPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ReversalPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.UnitOfWorkPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.ReversalStatus;
import java.time.Clock;

public final class ReversalReplyService implements ApplyReversalReplyUseCase {

    private final UnitOfWorkPort unitOfWork;
    private final ReversalPort reversals;
    private final ProcessedEventPort processedEvents;
    private final ReversalSaga saga;
    private final Clock clock;

    public ReversalReplyService(
            UnitOfWorkPort unitOfWork,
            ReversalPort reversals,
            ProcessedEventPort processedEvents,
            ReversalSaga saga,
            Clock clock) {
        this.unitOfWork = unitOfWork;
        this.reversals = reversals;
        this.processedEvents = processedEvents;
        this.saga = saga;
        this.clock = clock;
    }

    @Override
    public void apply(Reply reply) {
        unitOfWork.run(() -> {
            if (!processedEvents.markProcessed(reply.eventId(), reply.eventType())) {
                return;
            }
            Reversal reversal = reversals
                    .lockById(reply.reversalId())
                    .orElseThrow(() -> new DomainException(DomainException.Code.NOT_FOUND, "Unknown reversal"));
            ReversalStatus previous = reversal.status();
            if (reply.completed()) {
                reversal.completeStep(reply.step(), reply.paymentId(), clock.instant());
            } else {
                reversal.failStep(reply.step(), reply.paymentId());
            }
            saga.conclude(reversal, previous, reply.errorCode());
        });
    }
}

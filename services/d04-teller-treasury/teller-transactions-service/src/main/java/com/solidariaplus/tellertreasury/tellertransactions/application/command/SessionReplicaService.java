package com.solidariaplus.tellertreasury.tellertransactions.application.command;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ReplicateSessionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ProcessedEventPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SessionReplicaPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.UnitOfWorkPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;
import java.time.Instant;
import java.util.UUID;

/** Sessions of MS-09, applied once per event. */
public final class SessionReplicaService implements ReplicateSessionUseCase {

    private final UnitOfWorkPort unitOfWork;
    private final SessionReplicaPort sessions;
    private final ProcessedEventPort processedEvents;

    public SessionReplicaService(
            UnitOfWorkPort unitOfWork, SessionReplicaPort sessions, ProcessedEventPort processedEvents) {
        this.unitOfWork = unitOfWork;
        this.sessions = sessions;
        this.processedEvents = processedEvents;
    }

    @Override
    public void opened(UUID eventId, TillSession session) {
        unitOfWork.run(() -> {
            if (processedEvents.markProcessed(eventId, "SessionOpened")) {
                sessions.save(session);
            }
        });
    }

    @Override
    public void closed(UUID eventId, SessionId sessionId, Instant closedAt) {
        unitOfWork.run(() -> {
            if (!processedEvents.markProcessed(eventId, "SessionClosed")) {
                return;
            }
            // Thrown inside the unit of work, so the event is retried
            TillSession session = sessions.findById(sessionId)
                    .orElseThrow(() -> new DomainException(DomainException.Code.NOT_FOUND, "Unknown session"));
            sessions.save(session.close(closedAt));
        });
    }
}

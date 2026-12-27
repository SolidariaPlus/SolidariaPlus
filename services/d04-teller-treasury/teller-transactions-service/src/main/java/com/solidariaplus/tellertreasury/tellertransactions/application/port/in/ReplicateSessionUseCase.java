package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;
import java.time.Instant;
import java.util.UUID;

public interface ReplicateSessionUseCase {

    void opened(UUID eventId, TillSession session);

    void closed(UUID eventId, SessionId sessionId, Instant closedAt);
}

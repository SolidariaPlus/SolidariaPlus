package com.solidariaplus.tellertreasury.vaultreconciliation.service;

import com.solidariaplus.tellertreasury.vaultreconciliation.model.SessionStatus;
import com.solidariaplus.tellertreasury.vaultreconciliation.repository.TillSessionRepository;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Projection of the expected cash of the open sessions (RF-09-03). */
@Service
public class ExpectedCashService {

    private static final Logger LOG = LoggerFactory.getLogger(ExpectedCashService.class);

    private final TillSessionRepository sessions;
    private final JdbcClient jdbc;
    private final ApplicationEventPublisher notices;

    public ExpectedCashService(TillSessionRepository sessions, JdbcClient jdbc, ApplicationEventPublisher notices) {
        this.sessions = sessions;
        this.jdbc = jdbc;
        this.notices = notices;
    }

    /** A redelivered event changes nothing: its id is stored in the same transaction. */
    @Transactional
    public void apply(UUID eventId, String eventType, UUID sessionId, long changeCents) {
        int fresh = jdbc.sql("INSERT INTO processed_events (event_id, event_type) VALUES (:id, :type)"
                        + " ON CONFLICT DO NOTHING")
                .param("id", eventId)
                .param("type", eventType)
                .update();
        if (fresh == 0) {
            return;
        }
        sessions.findBySessionId(sessionId)
                .filter(session -> session.status() == SessionStatus.OPEN)
                .ifPresentOrElse(
                        session -> {
                            session.apply(changeCents);
                            notices.publishEvent(SessionNotice.toTeller(
                                    session.tellerSub(),
                                    "expectedCash",
                                    sessionId,
                                    Map.of("expectedCash", session.expectedCashCents())));
                        },
                        () -> LOG.warn("Event {} ignored: session {} is not open", eventId, sessionId));
    }
}

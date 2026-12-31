package com.solidariaplus.tellertreasury.vaultreconciliation.service;

import com.solidariaplus.tellertreasury.vaultreconciliation.model.BusinessRuleException;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.CashCount;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.MovementReason;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.SessionStatus;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.TillSession;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.Vault;
import com.solidariaplus.tellertreasury.vaultreconciliation.repository.OpeningAuthorizationRepository;
import com.solidariaplus.tellertreasury.vaultreconciliation.repository.SessionDifferenceRepository;
import com.solidariaplus.tellertreasury.vaultreconciliation.repository.TillSessionRepository;
import com.solidariaplus.tellertreasury.vaultreconciliation.repository.VaultMovementRepository;
import com.solidariaplus.tellertreasury.vaultreconciliation.repository.VaultRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Opening and closing of till sessions: the session, the vault and the event change together. */
@Service
@Transactional
public class SessionCommandService {

    private static final Logger LOG = LoggerFactory.getLogger(SessionCommandService.class);
    static final ZoneId BUSINESS_ZONE = ZoneId.of("America/Guayaquil");
    private static final int MAX_STATION_LENGTH = 20;

    private final VaultRepository vaults;
    private final VaultMovementRepository movements;
    private final TillSessionRepository sessions;
    private final SessionDifferenceRepository differences;
    private final OutboxService outbox;
    private final OpeningAuthorizationRepository authorizations;
    private final Clock clock;
    private final ApplicationEventPublisher notices;

    public SessionCommandService(
            VaultRepository vaults,
            VaultMovementRepository movements,
            TillSessionRepository sessions,
            SessionDifferenceRepository differences,
            OutboxService outbox,
            OpeningAuthorizationRepository authorizations,
            Clock clock,
            ApplicationEventPublisher notices) {
        this.vaults = vaults;
        this.movements = movements;
        this.sessions = sessions;
        this.differences = differences;
        this.outbox = outbox;
        this.authorizations = authorizations;
        this.clock = clock;
        this.notices = notices;
    }

    public TillSession open(String teller, String stationId, CashCount count) {
        if (stationId.isBlank() || stationId.length() > MAX_STATION_LENGTH) {
            throw new BusinessRuleException(BusinessRuleException.Code.VALIDATION_FAILED, "Invalid station");
        }
        // The lock of the vault also serializes two openings of the same teller
        Vault vault = lockVault();
        if (sessions.findByTellerSubAndStatus(teller, SessionStatus.OPEN).isPresent()) {
            throw new BusinessRuleException(
                    BusinessRuleException.Code.SESSION_ALREADY_OPEN, "The teller already has an open session");
        }
        UUID authorization = authorizationToOpen(teller);
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, BUSINESS_ZONE);
        TillSession session = TillSession.open(teller, stationId.strip(), count, today, now);
        movements.save(vault.move(
                -session.openingCashCents(), MovementReason.SESSION_OPENED, session.sessionId(), today, now));
        session.authorizedBy(authorization);
        sessions.save(session);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sessionId", session.sessionId().toString());
        data.put("tellerSub", teller);
        data.put("stationId", session.stationId());
        data.put("openingCashCents", session.openingCashCents());
        data.put("businessDate", today.toString());
        data.put("openedAt", now.toString());
        outbox.append("SessionOpened", session.sessionId(), data);
        return session;
    }

    public TillSession close(
            String teller, UUID sessionId, CashCount count, String justification, OptionalLong tellerWindowNet) {
        TillSession session = sessions.findBySessionIdAndTellerSub(sessionId, teller)
                .orElseThrow(() -> new BusinessRuleException(BusinessRuleException.Code.NOT_FOUND, "Unknown session"));
        Instant now = clock.instant();
        if (tellerWindowNet.isPresent() && session.status() == SessionStatus.OPEN) {
            reconcile(session, tellerWindowNet.getAsLong());
        }
        session.close(count, justification, now).ifPresent(difference -> {
            differences.save(difference);
            notices.publishEvent(SessionNotice.toBoard(
                    "sessionDifference",
                    sessionId,
                    Map.of("differenceId", difference.differenceId(), "difference", session.differenceCents())));
        });
        movements.save(lockVault()
                .move(
                        count.total(),
                        MovementReason.SESSION_CLOSED,
                        sessionId,
                        LocalDate.ofInstant(now, BUSINESS_ZONE),
                        now));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sessionId", sessionId.toString());
        data.put("countedCashCents", session.countedCashCents());
        data.put("expectedCashCents", session.expectedCashCents());
        data.put("differenceCents", session.differenceCents());
        data.put("status", session.status().name());
        data.put("closedAt", now.toString());
        outbox.append("SessionClosed", sessionId, data);
        return session;
    }

    /** Null when nothing is pending; otherwise an authorization given after the difference (RF-09-10). */
    private UUID authorizationToOpen(String teller) {
        return sessions.findFirstByTellerSubAndStatusOrderByClosedAtDesc(
                        teller, SessionStatus.DIFFERENCE_PENDING_ACKNOWLEDGEMENT)
                .map(pending -> authorizations
                        .findUnused(teller, pending.closedAt())
                        .orElseThrow(() -> new BusinessRuleException(
                                BusinessRuleException.Code.OPENING_AUTHORIZATION_REQUIRED,
                                "A difference is pending: the Board must authorize the opening"))
                        .authorizationId())
                .orElse(null);
    }

    private void reconcile(TillSession session, long tellerWindowNet) {
        long ownFigure = session.expectedCashCents();
        if (session.reconcileWith(tellerWindowNet)) {
            LOG.warn("Expected cash of session {} diverges from MS-08", session.sessionId());
            notices.publishEvent(SessionNotice.toBoard(
                    "cashDivergence",
                    session.sessionId(),
                    Map.of("ownFigure", ownFigure, "tellerWindowFigure", session.expectedCashCents())));
        }
    }

    private Vault lockVault() {
        return vaults.findFirstByOrderByName()
                .orElseThrow(() ->
                        new BusinessRuleException(BusinessRuleException.Code.NOT_FOUND, "No vault is registered"));
    }
}

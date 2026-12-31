package com.solidariaplus.tellertreasury.vaultreconciliation.service;

import com.solidariaplus.tellertreasury.vaultreconciliation.model.BusinessRuleException;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.CashCount;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.MovementReason;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.SessionStatus;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.TillSession;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.Vault;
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
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Opening and closing of till sessions: the session, the vault and the event change together. */
@Service
@Transactional
public class SessionCommandService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("America/Guayaquil");
    private static final int MAX_STATION_LENGTH = 20;

    private final VaultRepository vaults;
    private final VaultMovementRepository movements;
    private final TillSessionRepository sessions;
    private final SessionDifferenceRepository differences;
    private final OutboxService outbox;
    private final Clock clock;

    public SessionCommandService(
            VaultRepository vaults,
            VaultMovementRepository movements,
            TillSessionRepository sessions,
            SessionDifferenceRepository differences,
            OutboxService outbox,
            Clock clock) {
        this.vaults = vaults;
        this.movements = movements;
        this.sessions = sessions;
        this.differences = differences;
        this.outbox = outbox;
        this.clock = clock;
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
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, BUSINESS_ZONE);
        TillSession session = TillSession.open(teller, stationId.strip(), count, today, now);
        movements.save(vault.move(
                -session.openingCashCents(), MovementReason.SESSION_OPENED, session.sessionId(), today, now));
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

    public TillSession close(String teller, UUID sessionId, CashCount count, String justification) {
        TillSession session = sessions.findBySessionIdAndTellerSub(sessionId, teller)
                .orElseThrow(() -> new BusinessRuleException(BusinessRuleException.Code.NOT_FOUND, "Unknown session"));
        Instant now = clock.instant();
        session.close(count, justification, now).ifPresent(differences::save);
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

    private Vault lockVault() {
        return vaults.findFirstByOrderByName()
                .orElseThrow(() ->
                        new BusinessRuleException(BusinessRuleException.Code.NOT_FOUND, "No vault is registered"));
    }
}

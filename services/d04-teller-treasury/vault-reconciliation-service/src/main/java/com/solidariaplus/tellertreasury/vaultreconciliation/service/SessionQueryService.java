package com.solidariaplus.tellertreasury.vaultreconciliation.service;

import com.solidariaplus.tellertreasury.vaultreconciliation.model.SessionStatus;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.TillSession;
import com.solidariaplus.tellertreasury.vaultreconciliation.repository.TillSessionRepository;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read side of the till sessions. */
@Service
@Transactional(readOnly = true)
public class SessionQueryService {

    private final TillSessionRepository sessions;

    public SessionQueryService(TillSessionRepository sessions) {
        this.sessions = sessions;
    }

    public Optional<TillSession> current(String teller) {
        return sessions.findByTellerSubAndStatus(teller, SessionStatus.OPEN);
    }
}

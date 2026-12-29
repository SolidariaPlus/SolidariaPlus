package com.solidariaplus.tellertreasury.tellertransactions.application.query;

import com.solidariaplus.tellertreasury.tellertransactions.application.TellerSettings;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetOpenSessionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetSessionCashSummaryUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SessionReplicaPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.SessionCash;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.SessionCashSummary;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;
import java.util.Optional;

public final class SessionCashSummaryService implements GetSessionCashSummaryUseCase, GetOpenSessionUseCase {

    private final SessionReplicaPort sessions;
    private final TransactionPort transactions;
    private final TellerSettings settings;

    public SessionCashSummaryService(
            SessionReplicaPort sessions, TransactionPort transactions, TellerSettings settings) {
        this.sessions = sessions;
        this.transactions = transactions;
        this.settings = settings;
    }

    @Override
    public SessionCashSummary summary(SessionId sessionId) {
        TillSession session = sessions.findById(sessionId)
                .orElseThrow(() -> new DomainException(DomainException.Code.NOT_FOUND, "Session not found"));
        return cashOf(session).summary();
    }

    @Override
    public Optional<OpenSession> open(Subject teller) {
        return sessions.findOpenByTeller(teller).map(session -> {
            SessionCash cash = cashOf(session);
            return new OpenSession(
                    session,
                    cash.summary(),
                    cash.available(),
                    settings.cashLimit().singleOperationLimit());
        });
    }

    private SessionCash cashOf(TillSession session) {
        return SessionCash.of(session.openingCash(), transactions.cashFlows(session.id()));
    }
}

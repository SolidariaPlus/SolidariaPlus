package com.solidariaplus.tellertreasury.tellertransactions.application.query;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetSessionCashSummaryUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SessionReplicaPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.SessionCash;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.SessionCashSummary;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;

public final class SessionCashSummaryService implements GetSessionCashSummaryUseCase {

    private final SessionReplicaPort sessions;
    private final TransactionPort transactions;

    public SessionCashSummaryService(SessionReplicaPort sessions, TransactionPort transactions) {
        this.sessions = sessions;
        this.transactions = transactions;
    }

    @Override
    public SessionCashSummary summary(SessionId sessionId) {
        TillSession session = sessions.findById(sessionId)
                .orElseThrow(() -> new DomainException(DomainException.Code.NOT_FOUND, "Session not found"));
        return SessionCash.of(session.openingCash(), transactions.findBySession(sessionId))
                .summary();
    }
}

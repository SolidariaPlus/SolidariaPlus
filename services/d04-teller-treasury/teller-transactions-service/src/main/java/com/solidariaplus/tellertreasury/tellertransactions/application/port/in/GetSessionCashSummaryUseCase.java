package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.SessionCashSummary;

public interface GetSessionCashSummaryUseCase {

    SessionCashSummary summary(SessionId sessionId);
}

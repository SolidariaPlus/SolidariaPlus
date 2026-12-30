package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.SessionCashSummary;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;
import java.util.Optional;

public interface GetOpenSessionUseCase {

    record OpenSession(
            TillSession session, SessionCashSummary summary, MoneyCents cashOnHand, MoneyCents singleOperationLimit) {}

    Optional<OpenSession> open(Subject teller);
}

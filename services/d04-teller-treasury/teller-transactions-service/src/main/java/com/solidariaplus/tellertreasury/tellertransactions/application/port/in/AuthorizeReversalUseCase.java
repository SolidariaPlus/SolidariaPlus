package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;

public interface AuthorizeReversalUseCase {

    Reversal authorize(ReversalId reversalId, Subject authorizer);
}

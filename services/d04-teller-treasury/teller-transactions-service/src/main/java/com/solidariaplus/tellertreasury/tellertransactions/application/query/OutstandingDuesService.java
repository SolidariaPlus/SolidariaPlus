package com.solidariaplus.tellertreasury.tellertransactions.application.query;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetOutstandingDuesUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ContributionDuesPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;

/** Display only; when MS-04 is down the teller types the amounts. */
public final class OutstandingDuesService implements GetOutstandingDuesUseCase {

    private final ContributionDuesPort dues;

    public OutstandingDuesService(ContributionDuesPort dues) {
        this.dues = dues;
    }

    @Override
    public ContributionDuesPort.OutstandingDues dues(MemberId memberId) {
        return dues.outstanding(memberId);
    }
}

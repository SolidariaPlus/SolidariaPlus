package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ContributionDuesPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;

public interface GetOutstandingDuesUseCase {

    ContributionDuesPort.OutstandingDues dues(MemberId memberId);
}

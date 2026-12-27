package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.WithdrawalCode;
import java.time.Instant;

public interface IssueWithdrawalCodeUseCase {

    record IssuedCode(WithdrawalCode code, Instant expiresAt) {}

    IssuedCode issue(MemberId memberId);
}

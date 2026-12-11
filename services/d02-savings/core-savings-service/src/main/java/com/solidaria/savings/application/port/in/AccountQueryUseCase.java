package com.solidaria.savings.application.port.in;

import com.solidaria.savings.domain.Account;
import com.solidaria.savings.domain.Hold;
import com.solidaria.savings.domain.SettlementPosition;
import java.time.Instant;
import java.util.List;

public interface AccountQueryUseCase {

    Account getAccount(String accountId);

    List<Hold> getActiveHolds(String accountId);

    java.math.BigDecimal getClosingBalance(String accountId, Instant asOf);

    SettlementPosition getSettlementPosition(String accountId, Instant asOf);
}

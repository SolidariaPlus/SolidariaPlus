package com.solidaria.savings.application.query;

import com.solidaria.savings.application.port.in.AccountQueryUseCase;
import com.solidaria.savings.domain.Account;
import com.solidaria.savings.domain.Hold;
import com.solidaria.savings.domain.SettlementPosition;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class AccountQueryUseCaseImpl implements AccountQueryUseCase {

    @Override
    public Account getAccount(String accountId) {
        throw new UnsupportedOperationException("Not implemented in scaffold");
    }

    @Override
    public List<Hold> getActiveHolds(String accountId) {
        throw new UnsupportedOperationException("Not implemented in scaffold");
    }

    @Override
    public BigDecimal getClosingBalance(String accountId, Instant asOf) {
        throw new UnsupportedOperationException("Not implemented in scaffold");
    }

    @Override
    public SettlementPosition getSettlementPosition(String accountId, Instant asOf) {
        throw new UnsupportedOperationException("Not implemented in scaffold");
    }
}

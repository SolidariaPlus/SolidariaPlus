package com.solidaria.savings.application.query;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.CommandSupport;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.exception.SavingsApplicationException.Kind;
import com.solidaria.savings.application.port.in.AccountQueryUseCase;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.domain.Account;
import com.solidaria.savings.domain.AccountStatus;
import com.solidaria.savings.domain.Hold;
import com.solidaria.savings.domain.SettlementPosition;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read side offered to the synchronous clients. Balances come from the projection, holds from the ledger. */
@Service
public class AccountQueryUseCaseImpl implements AccountQueryUseCase {

    private static final String CURRENCY = "USD";

    private final AccountProjectionPort projection;
    private final AccountEventStorePort eventStore;
    private final EventReplayRebuilder replay;
    private final GetSettlementPositionUseCase settlementPosition;

    public AccountQueryUseCaseImpl(
            AccountProjectionPort projection,
            AccountEventStorePort eventStore,
            EventReplayRebuilder replay,
            GetSettlementPositionUseCase settlementPosition) {
        this.projection = projection;
        this.eventStore = eventStore;
        this.replay = replay;
        this.settlementPosition = settlementPosition;
    }

    @Override
    @Transactional(readOnly = true)
    public Account getAccount(String accountId) {
        AccountProjectionView view = view(accountId);
        return new Account(
                view.accountId(),
                AccountStatus.valueOf(view.status()),
                CURRENCY,
                view.openedAt(),
                BigInteger.valueOf(view.availableCents()),
                BigInteger.valueOf(view.heldCents()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Hold> getActiveHolds(String accountId) {
        view(accountId);
        return List.copyOf(CommandSupport.load(eventStore, replay, accountId)
                .getActiveHolds()
                .values());
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal getClosingBalance(String accountId, Instant asOf) {
        long total = settlementPosition
                .execute(new GetSettlementPositionUseCase.GetSettlementPositionQuery(accountId, asOf))
                .totalBalance()
                .minorUnits();
        return BigDecimal.valueOf(total, 2);
    }

    @Override
    @Transactional(readOnly = true)
    public SettlementPosition getSettlementPosition(String accountId, Instant asOf) {
        GetSettlementPositionUseCase.SettlementPositionDto dto = settlementPosition.execute(
                new GetSettlementPositionUseCase.GetSettlementPositionQuery(accountId, asOf));
        return new SettlementPosition(
                dto.accountId(),
                BigInteger.valueOf(dto.availableBalance().minorUnits()),
                BigInteger.valueOf(dto.heldBalance().minorUnits()),
                dto.totalBalance().currencyCode(),
                dto.asOf());
    }

    private AccountProjectionView view(String accountId) {
        return projection
                .findByAccountId(accountId)
                .orElseThrow(() ->
                        new SavingsApplicationException(Kind.ACCOUNT_NOT_FOUND, "Account not found: " + accountId));
    }
}

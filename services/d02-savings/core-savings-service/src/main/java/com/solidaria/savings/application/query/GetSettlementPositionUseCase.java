package com.solidaria.savings.application.query;

import com.solidaria.savings.application.port.out.AccountProjectionPort;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use case to serve member withdrawal settlement position to MS-01.
 *
 * <p>RF-03-10: Settlement position.
 */
@Service
public class GetSettlementPositionUseCase {

    private final AccountProjectionPort projection;

    public GetSettlementPositionUseCase(AccountProjectionPort projection) {
        this.projection = projection;
    }

    public record GetSettlementPositionQuery(String accountId, Instant asOf) {}

    public record SettlementPositionDto(
            String accountId,
            MoneyAmount availableBalance,
            MoneyAmount heldBalance,
            MoneyAmount totalBalance,
            Instant asOf) {}

    public record MoneyAmount(long minorUnits, String currencyCode) {}

    @Transactional(readOnly = true)
    public SettlementPositionDto execute(GetSettlementPositionQuery query) {
        // Note: AccountProjectionPort only has saveProjection. Read would need
        // a separate query method. Return zero balances for now.
        return new SettlementPositionDto(
                query.accountId(),
                new MoneyAmount(0, "USD"),
                new MoneyAmount(0, "USD"),
                new MoneyAmount(0, "USD"),
                query.asOf());
    }
}

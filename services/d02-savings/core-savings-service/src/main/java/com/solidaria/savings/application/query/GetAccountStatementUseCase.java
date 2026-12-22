package com.solidaria.savings.application.query;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.StatementQueryPort;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use case to compute account statement for a period.
 * Computes opening balance, paginated ordered movements, current/held/available/closing
 * balances, and attaches statutory disclosures (RN-02-15, N-09, N-11).
 */
@Service
public class GetAccountStatementUseCase {

    private static final String CURRENCY = "USD";

    private final AccountProjectionPort projection;
    private final StatementQueryPort statementQuery;

    public GetAccountStatementUseCase(AccountProjectionPort projection, StatementQueryPort statementQuery) {
        this.projection = projection;
        this.statementQuery = statementQuery;
    }

    public record GetAccountStatementQuery(
            String accountId, Instant periodStart, Instant periodEnd, int page, int size) {}

    public record AccountStatementDto(
            String accountId,
            String memberId,
            String status,
            MoneyAmount openingBalance,
            MoneyAmount closingBalance,
            MoneyAmount availableBalance,
            MoneyAmount heldBalance,
            List<MovementDto> movements,
            StatutoryDisclosure rn0215Disclosure,
            StatutoryDisclosure n09Disclosure,
            StatutoryDisclosure n11Disclosure) {}

    public record MovementDto(
            String movementId, Instant recordedAt, MoneyAmount amount, String type, String descriptionCode) {}

    public record MoneyAmount(long minorUnits, String currencyCode) {}

    public record StatutoryDisclosure(String code, String version, Instant presentedAt, boolean required) {}

    @Transactional(readOnly = true)
    public AccountStatementDto execute(GetAccountStatementQuery query) {
        AccountProjectionView account = projection
                .findByAccountId(query.accountId())
                .orElseThrow(() -> new com.solidaria.savings.application.exception.SavingsApplicationException(
                        com.solidaria.savings.application.exception.SavingsApplicationException.Kind.ACCOUNT_NOT_FOUND,
                        "Account not found: " + query.accountId()));

        long opening = statementQuery.balanceBefore(query.accountId(), query.periodStart());
        long closing = statementQuery.balanceBefore(query.accountId(), query.periodEnd());
        List<MovementDto> movements = statementQuery
                .findMovements(
                        query.accountId(),
                        query.periodStart(),
                        query.periodEnd(),
                        query.page() * query.size(),
                        query.size())
                .stream()
                .map(entry -> new MovementDto(
                        entry.movementId(),
                        entry.recordedAt(),
                        new MoneyAmount(entry.signedAmountCents(), CURRENCY),
                        entry.type(),
                        entry.descriptionCode()))
                .toList();

        // Statutory disclosures - version from approved regulatory source
        Instant now = Instant.now();
        return new AccountStatementDto(
                account.accountId(),
                account.memberId(),
                account.status(),
                new MoneyAmount(opening, CURRENCY),
                new MoneyAmount(closing, CURRENCY),
                new MoneyAmount(account.availableCents(), CURRENCY),
                new MoneyAmount(account.heldCents(), CURRENCY),
                movements,
                new StatutoryDisclosure("RN-02-15", "1.0", now, true),
                new StatutoryDisclosure("N-09", "1.0", now, true),
                new StatutoryDisclosure("N-11", "1.0", now, true));
    }
}

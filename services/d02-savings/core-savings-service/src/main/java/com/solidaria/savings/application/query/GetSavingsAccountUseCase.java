package com.solidaria.savings.application.query;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.exception.SavingsApplicationException.Kind;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.query.GetAccountStatementUseCase.StatutoryDisclosure;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The account as the member sees it, with the statutory disclosures that accompany it (RN-02-15, N-09, N-11). */
@Service
public class GetSavingsAccountUseCase {

    private static final String CURRENCY = "USD";

    private final AccountProjectionPort projection;

    public GetSavingsAccountUseCase(AccountProjectionPort projection) {
        this.projection = projection;
    }

    public record GetSavingsAccountQuery(String accountId) {}

    /** {@code memberId} is the owner; transports use it to decide whether the caller may see the account. */
    public record SavingsAccountDto(
            String accountId,
            String memberId,
            String status,
            String currencyCode,
            Instant openedAt,
            long balanceCents,
            long availableCents,
            long heldCents,
            StatutoryDisclosure rn0215Disclosure,
            StatutoryDisclosure n09Disclosure,
            StatutoryDisclosure n11Disclosure) {}

    @Transactional(readOnly = true)
    public SavingsAccountDto execute(GetSavingsAccountQuery query) {
        return projection
                .findByAccountId(query.accountId())
                .map(GetSavingsAccountUseCase::toDto)
                .orElseThrow(() -> new SavingsApplicationException(
                        Kind.ACCOUNT_NOT_FOUND, "Account not found: " + query.accountId()));
    }

    @Transactional(readOnly = true)
    public SavingsAccountDto executeByMember(String memberId) {
        return projection
                .findByMemberId(memberId)
                .map(GetSavingsAccountUseCase::toDto)
                .orElseThrow(() ->
                        new SavingsApplicationException(Kind.ACCOUNT_NOT_FOUND, "The member has no savings account"));
    }

    private static SavingsAccountDto toDto(AccountProjectionView account) {
        Instant now = Instant.now();
        return new SavingsAccountDto(
                account.accountId(),
                account.memberId(),
                account.status(),
                CURRENCY,
                account.openedAt(),
                account.balanceCents(),
                account.availableCents(),
                account.heldCents(),
                new StatutoryDisclosure("RN-02-15", "1.0", now, true),
                new StatutoryDisclosure("N-09", "1.0", now, true),
                new StatutoryDisclosure("N-11", "1.0", now, true));
    }
}

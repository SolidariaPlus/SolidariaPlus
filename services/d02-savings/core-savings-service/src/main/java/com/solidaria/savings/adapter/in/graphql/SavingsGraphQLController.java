package com.solidaria.savings.adapter.in.graphql;

import com.solidaria.savings.application.command.RebuildAccountUseCase;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.exception.SavingsApplicationException.Kind;
import com.solidaria.savings.application.query.GetAccountStatementUseCase;
import com.solidaria.savings.application.query.GetSavingsAccountUseCase;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

/**
 * GraphQL API of {@code contracts/graphql/core-savings.graphql}. Members see only their own account (claim
 * {@code mid}); tellers and the board see any account; rebuilding a projection is restricted to the board (ACT-04).
 */
@Controller
public class SavingsGraphQLController {

    static final ZoneId BUSINESS_ZONE = ZoneId.of("America/Guayaquil");
    /** The contract has no paging for statements; a month holds far fewer movements than this. */
    static final int STATEMENT_MOVEMENT_LIMIT = 500;

    private final GetSavingsAccountUseCase accountUseCase;
    private final GetAccountStatementUseCase statementUseCase;
    private final RebuildAccountUseCase rebuildUseCase;

    public SavingsGraphQLController(
            GetSavingsAccountUseCase accountUseCase,
            GetAccountStatementUseCase statementUseCase,
            RebuildAccountUseCase rebuildUseCase) {
        this.accountUseCase = accountUseCase;
        this.statementUseCase = statementUseCase;
        this.rebuildUseCase = rebuildUseCase;
    }

    public record DisclosureView(String code, String version, OffsetDateTime presentedAt, boolean required) {}

    public record SavingsAccountView(
            UUID accountId,
            String accountReference,
            String status,
            String currencyCode,
            OffsetDateTime openedAt,
            long balance,
            long availableBalance,
            long heldBalance,
            DisclosureView rn0215Disclosure,
            DisclosureView n09Disclosure,
            DisclosureView n11Disclosure) {}

    public record MovementView(
            UUID movementId,
            String type,
            OffsetDateTime recordedAt,
            long amount,
            String currencyCode,
            String descriptionCode) {}

    public record AccountStatementView(
            SavingsAccountView account,
            LocalDate periodStart,
            LocalDate periodEnd,
            long openingBalance,
            long closingBalance,
            List<MovementView> movements,
            DisclosureView rn0215Disclosure,
            DisclosureView n09Disclosure,
            DisclosureView n11Disclosure) {}

    public record AccountStatementInput(UUID accountId, LocalDate periodStart, LocalDate periodEnd) {}

    public record RebuildAccountProjectionInput(UUID accountId, String idempotencyKey, OffsetDateTime requestedAt) {}

    public record SavingsErrorView(String code, String correlationId) {}

    public record RebuildPayload(boolean accepted, String correlationId, SavingsErrorView error) {}

    @QueryMapping
    @PreAuthorize("hasAnyRole('MEMBER', 'TELLER', 'BOARD')")
    public SavingsAccountView savingsAccount(@Argument UUID accountId, Authentication caller) {
        GetSavingsAccountUseCase.SavingsAccountDto account =
                accountUseCase.execute(new GetSavingsAccountUseCase.GetSavingsAccountQuery(accountId.toString()));
        requireAccess(caller, account.memberId());
        return toView(account);
    }

    @QueryMapping
    @PreAuthorize("hasRole('MEMBER')")
    public SavingsAccountView mySavingsAccount(Authentication caller) {
        String memberId = memberIdOf(caller);
        if (memberId == null) {
            throw new AccessDeniedException("The token names no member");
        }
        return toView(accountUseCase.executeByMember(memberId));
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('MEMBER', 'TELLER', 'BOARD')")
    public SavingsAccountView savingsAccountByMember(@Argument UUID memberId, Authentication caller) {
        requireAccess(caller, memberId.toString());
        return toView(accountUseCase.executeByMember(memberId.toString()));
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('MEMBER', 'TELLER', 'BOARD')")
    public AccountStatementView accountStatement(@Argument AccountStatementInput input, Authentication caller) {
        if (input.periodEnd().isBefore(input.periodStart())) {
            throw new SavingsApplicationException(Kind.VALIDATION_FAILED, "periodEnd is before periodStart");
        }
        GetSavingsAccountUseCase.SavingsAccountDto account =
                accountUseCase.execute(new GetSavingsAccountUseCase.GetSavingsAccountQuery(
                        input.accountId().toString()));
        requireAccess(caller, account.memberId());

        // The period covers whole business days of America/Guayaquil; the end is exclusive (start of the next day)
        Instant from = input.periodStart().atStartOfDay(BUSINESS_ZONE).toInstant();
        Instant to = input.periodEnd().plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant();
        GetAccountStatementUseCase.AccountStatementDto statement =
                statementUseCase.execute(new GetAccountStatementUseCase.GetAccountStatementQuery(
                        input.accountId().toString(), from, to, 0, STATEMENT_MOVEMENT_LIMIT));

        return new AccountStatementView(
                toView(account),
                input.periodStart(),
                input.periodEnd(),
                statement.openingBalance().minorUnits(),
                statement.closingBalance().minorUnits(),
                statement.movements().stream()
                        .map(movement -> new MovementView(
                                UUID.fromString(movement.movementId()),
                                movement.type(),
                                utc(movement.recordedAt()),
                                movement.amount().minorUnits(),
                                movement.amount().currencyCode(),
                                // Interest has no description, and the contract does not allow null
                                Objects.requireNonNullElse(movement.descriptionCode(), "")))
                        .toList(),
                disclosure(statement.rn0215Disclosure()),
                disclosure(statement.n09Disclosure()),
                disclosure(statement.n11Disclosure()));
    }

    @MutationMapping
    @PreAuthorize("hasRole('BOARD')")
    public RebuildPayload rebuildAccountProjection(@Argument RebuildAccountProjectionInput input) {
        String correlationId = UUID.randomUUID().toString();
        RebuildAccountUseCase.RebuildAccountResult result =
                rebuildUseCase.execute(new RebuildAccountUseCase.RebuildAccountCommand(
                        input.accountId().toString()));
        if (!result.rebuilt()) {
            return new RebuildPayload(false, correlationId, new SavingsErrorView("ACCOUNT_NOT_FOUND", correlationId));
        }
        return new RebuildPayload(true, correlationId, null);
    }

    /** A member may only read their own account; staff may read any. */
    private static void requireAccess(Authentication caller, String ownerMemberId) {
        boolean staff = caller.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(authority -> authority.equals("ROLE_TELLER") || authority.equals("ROLE_BOARD"));
        if (staff) {
            return;
        }
        String memberId = memberIdOf(caller);
        if (memberId == null || !memberId.equals(ownerMemberId)) {
            throw new AccessDeniedException("The account belongs to another member");
        }
    }

    private static String memberIdOf(Authentication caller) {
        return caller.getPrincipal() instanceof Jwt jwt ? jwt.getClaimAsString("mid") : null;
    }

    private static SavingsAccountView toView(GetSavingsAccountUseCase.SavingsAccountDto account) {
        return new SavingsAccountView(
                UUID.fromString(account.accountId()),
                account.accountId(),
                account.status(),
                account.currencyCode(),
                utc(account.openedAt()),
                account.balanceCents(),
                account.availableCents(),
                account.heldCents(),
                disclosure(account.rn0215Disclosure()),
                disclosure(account.n09Disclosure()),
                disclosure(account.n11Disclosure()));
    }

    private static DisclosureView disclosure(GetAccountStatementUseCase.StatutoryDisclosure disclosure) {
        // The contract names the codes with underscores (RN_02_15)
        return new DisclosureView(
                disclosure.code().replace('-', '_'),
                disclosure.version(),
                utc(disclosure.presentedAt()),
                disclosure.required());
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}

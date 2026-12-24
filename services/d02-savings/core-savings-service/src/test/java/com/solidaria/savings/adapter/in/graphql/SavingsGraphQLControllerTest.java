package com.solidaria.savings.adapter.in.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.command.RebuildAccountUseCase;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.query.GetAccountStatementUseCase;
import com.solidaria.savings.application.query.GetSavingsAccountUseCase;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class SavingsGraphQLControllerTest {

    private static final UUID MEMBER = UUID.fromString("0193a1b2-0000-7000-8000-000000000001");
    private static final UUID ACCOUNT = UUID.fromString("0193a1b2-0000-7000-8000-0000000000aa");

    private SavingsGraphQLController controller;
    private GetAccountStatementUseCase statements;

    @BeforeEach
    void setUp() {
        AccountProjectionPort projection = mock(AccountProjectionPort.class);
        when(projection.findByMemberId(MEMBER.toString()))
                .thenReturn(Optional.of(new AccountProjectionView(
                        ACCOUNT.toString(),
                        MEMBER.toString(),
                        9_000,
                        2_000,
                        7_000,
                        "ACTIVE",
                        1,
                        Instant.EPOCH,
                        Instant.EPOCH)));
        Optional<AccountProjectionView> view = projection.findByMemberId(MEMBER.toString());
        when(projection.findByAccountId(ACCOUNT.toString())).thenReturn(view);
        statements = mock(GetAccountStatementUseCase.class);
        controller = new SavingsGraphQLController(
                new GetSavingsAccountUseCase(projection), statements, mock(RebuildAccountUseCase.class));
    }

    @Test
    void aMemberReadsTheAccountNamedByTheToken() {
        var account = controller.mySavingsAccount(caller("ROLE_MEMBER", MEMBER));

        assertThat(account.accountId()).isEqualTo(ACCOUNT);
        assertThat(account.availableBalance()).isEqualTo(7_000);
    }

    @Test
    void aMemberCannotReadTheAccountOfAnotherMember() {
        assertThatThrownBy(() -> controller.savingsAccountByMember(MEMBER, caller("ROLE_MEMBER", UUID.randomUUID())))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void theTellerReadsTheAccountOfAnyMember() {
        var account = controller.savingsAccountByMember(MEMBER, caller("ROLE_TELLER", null));

        assertThat(account.heldBalance()).isEqualTo(2_000);
    }

    @Test
    void anInterestMovementWithoutDescriptionDoesNotBreakTheStatement() {
        var zero = new GetAccountStatementUseCase.MoneyAmount(0, "USD");
        var disclosure = new GetAccountStatementUseCase.StatutoryDisclosure("RN-02-15", "1.0", Instant.EPOCH, true);
        var interest = new GetAccountStatementUseCase.MovementDto(
                UUID.randomUUID().toString(),
                Instant.EPOCH,
                new GetAccountStatementUseCase.MoneyAmount(50, "USD"),
                "INTEREST",
                null);
        when(statements.execute(any()))
                .thenReturn(new GetAccountStatementUseCase.AccountStatementDto(
                        ACCOUNT.toString(),
                        MEMBER.toString(),
                        "ACTIVE",
                        zero,
                        zero,
                        zero,
                        zero,
                        List.of(interest),
                        disclosure,
                        disclosure,
                        disclosure));

        var statement = controller.accountStatement(
                new SavingsGraphQLController.AccountStatementInput(ACCOUNT, LocalDate.EPOCH, LocalDate.EPOCH),
                caller("ROLE_TELLER", null));

        assertThat(statement.movements().getFirst().descriptionCode()).isEmpty();
    }

    private static Authentication caller(String role, UUID memberId) {
        Jwt.Builder token = Jwt.withTokenValue("token").header("alg", "none").subject("user");
        if (memberId != null) {
            token.claim("mid", memberId.toString());
        }
        return new JwtAuthenticationToken(token.build(), List.of(new SimpleGrantedAuthority(role)));
    }
}

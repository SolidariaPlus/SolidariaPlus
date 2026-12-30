package com.solidariaplus.tellertreasury.tellertransactions.adapter.in.graphql;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.InboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.AuthorizeReversalUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.IssueWithdrawalCodeUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RecordCollectionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RecordDepositUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RecordWithdrawalUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RequestReversalUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ResendOperationUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionItem;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.WithdrawalAuthorization;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

@Controller
@InboundAdapter
public class TellerMutationController {

    public record CollectionItemInput(Purpose purpose, long amount, UUID loanId) {}

    public record CashOperationInput(
            UUID idempotencyKey, UUID memberId, long cashReceived, List<CollectionItemInput> items) {}

    public record WithdrawalInput(
            UUID idempotencyKey, UUID memberId, long amount, String withdrawalCode, String attestation) {}

    public record WithdrawalCodeView(String code, OffsetDateTime expiresAt) {}

    private final RecordDepositUseCase deposits;
    private final RecordCollectionUseCase collections;
    private final RecordWithdrawalUseCase withdrawals;
    private final ResendOperationUseCase resend;
    private final IssueWithdrawalCodeUseCase codes;
    private final RequestReversalUseCase requests;
    private final AuthorizeReversalUseCase authorizations;

    public TellerMutationController(
            RecordDepositUseCase deposits,
            RecordCollectionUseCase collections,
            RecordWithdrawalUseCase withdrawals,
            ResendOperationUseCase resend,
            IssueWithdrawalCodeUseCase codes,
            RequestReversalUseCase requests,
            AuthorizeReversalUseCase authorizations) {
        this.deposits = deposits;
        this.collections = collections;
        this.withdrawals = withdrawals;
        this.resend = resend;
        this.codes = codes;
        this.requests = requests;
        this.authorizations = authorizations;
    }

    @MutationMapping
    @PreAuthorize("hasRole('TELLER')")
    public Views.Receipt recordDeposit(@Argument CashOperationInput input, @AuthenticationPrincipal Jwt jwt) {
        return Views.settled(deposits.deposit(command(input, jwt)));
    }

    @MutationMapping
    @PreAuthorize("hasRole('TELLER')")
    public Views.Receipt recordCollection(@Argument CashOperationInput input, @AuthenticationPrincipal Jwt jwt) {
        return Views.settled(collections.record(command(input, jwt)));
    }

    @MutationMapping
    @PreAuthorize("hasRole('TELLER')")
    public Views.Receipt recordWithdrawal(@Argument WithdrawalInput input, @AuthenticationPrincipal Jwt jwt) {
        return Views.settled(withdrawals.record(new RecordWithdrawalUseCase.Command(
                input.idempotencyKey(),
                Caller.subject(jwt),
                new MemberId(input.memberId()),
                new MoneyCents(input.amount()),
                WithdrawalAuthorization.of(input.withdrawalCode(), input.attestation()))));
    }

    @MutationMapping
    @PreAuthorize("hasRole('TELLER')")
    public Views.Receipt resendOperation(@Argument UUID transactionId, @AuthenticationPrincipal Jwt jwt) {
        return Views.settled(resend.resend(new TransactionId(transactionId), Caller.subject(jwt)));
    }

    @MutationMapping
    @PreAuthorize("hasRole('TELLER')")
    public Views.ReversalView requestReversal(
            @Argument UUID transactionId, @Argument String reason, @AuthenticationPrincipal Jwt jwt) {
        return Views.reversal(requests.request(new TransactionId(transactionId), reason, Caller.subject(jwt)));
    }

    @MutationMapping
    @PreAuthorize("hasRole('BOARD')")
    public Views.ReversalView authorizeReversal(@Argument UUID reversalId, @AuthenticationPrincipal Jwt jwt) {
        return Views.reversal(authorizations.authorize(new ReversalId(reversalId), Caller.subject(jwt)));
    }

    /** Only the member of the token: no argument selects another one. */
    @MutationMapping
    @PreAuthorize("hasRole('MEMBER')")
    public WithdrawalCodeView issueWithdrawalCode(@AuthenticationPrincipal Jwt jwt) {
        IssueWithdrawalCodeUseCase.IssuedCode issued = codes.issue(Caller.member(jwt));
        return new WithdrawalCodeView(issued.code().value(), Views.time(issued.expiresAt()));
    }

    private static RecordCollectionUseCase.Command command(CashOperationInput input, Jwt jwt) {
        List<TransactionItem> items = input.items().stream()
                .map(item -> new TransactionItem(
                        UUID.randomUUID(), item.purpose(), new MoneyCents(item.amount()), item.loanId()))
                .toList();
        return new RecordCollectionUseCase.Command(
                input.idempotencyKey(),
                Caller.subject(jwt),
                new MemberId(input.memberId()),
                new MoneyCents(input.cashReceived()),
                items);
    }
}

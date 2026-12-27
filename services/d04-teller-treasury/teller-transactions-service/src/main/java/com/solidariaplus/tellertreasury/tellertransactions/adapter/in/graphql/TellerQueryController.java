package com.solidariaplus.tellertreasury.tellertransactions.adapter.in.graphql;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.InboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetOutstandingDuesUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetReceiptUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetSessionCashSummaryUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ListTransactionsUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.VerifyReceiptUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ContributionDuesPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.ReversalStatus;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.SessionCashSummary;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

@Controller
@InboundAdapter
public class TellerQueryController {

    public record TransactionFilter(UUID sessionId, LocalDate businessDate, ReversalStatus reversalStatus) {}

    public record CashSummary(
            UUID sessionId, long received, long paidOut, long reversed, long net, int transactions, int unresolved) {}

    public record Due(UUID dueId, String dueType, String period, LocalDate dueDate, long outstanding) {}

    public record Dues(UUID memberId, List<Due> dues, long totalOutstanding) {}

    private final GetReceiptUseCase receipts;
    private final VerifyReceiptUseCase verification;
    private final GetSessionCashSummaryUseCase summaries;
    private final ListTransactionsUseCase listing;
    private final GetOutstandingDuesUseCase outstanding;

    public TellerQueryController(
            GetReceiptUseCase receipts,
            VerifyReceiptUseCase verification,
            GetSessionCashSummaryUseCase summaries,
            ListTransactionsUseCase listing,
            GetOutstandingDuesUseCase outstanding) {
        this.receipts = receipts;
        this.verification = verification;
        this.summaries = summaries;
        this.listing = listing;
        this.outstanding = outstanding;
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('TELLER', 'MEMBER')")
    public Views.Receipt receipt(@Argument String folio, @AuthenticationPrincipal Jwt jwt) {
        return Views.receipt(receipts.receipt(Folio.parse(folio), Caller.viewer(jwt)));
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('TELLER', 'MEMBER')")
    public boolean verifyReceipt(
            @Argument String folio,
            @Argument long total,
            @Argument String verificationCode,
            @AuthenticationPrincipal Jwt jwt) {
        return verification.verify(Folio.parse(folio), new MoneyCents(total), verificationCode, Caller.viewer(jwt));
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('TELLER', 'BOARD')")
    public CashSummary sessionCashSummary(@Argument UUID sessionId) {
        SessionCashSummary summary = summaries.summary(new SessionId(sessionId));
        return new CashSummary(
                sessionId,
                summary.received(),
                summary.paidOut(),
                summary.reversed(),
                summary.net(),
                summary.transactions(),
                summary.unresolved());
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('TELLER', 'BOARD')")
    public Views.TransactionPage transactions(
            @Argument TransactionFilter filter,
            @Argument int first,
            @Argument String after,
            @AuthenticationPrincipal Jwt jwt) {
        SessionId session = filter.sessionId() == null ? null : new SessionId(filter.sessionId());
        TransactionPort.Filter criteria =
                new TransactionPort.Filter(session, filter.businessDate(), filter.reversalStatus());
        return Views.page(listing.list(criteria, first, after, Caller.viewer(jwt)));
    }

    @QueryMapping
    @PreAuthorize("hasRole('TELLER')")
    public Dues outstandingDues(@Argument UUID memberId) {
        ContributionDuesPort.OutstandingDues found = outstanding.dues(new MemberId(memberId));
        List<Due> dues = found.dues().stream()
                .map(due -> new Due(
                        due.dueId(),
                        due.dueType(),
                        due.period(),
                        due.dueDate(),
                        due.outstanding().value()))
                .toList();
        return new Dues(memberId, dues, found.totalOutstanding().value());
    }
}

package com.solidariaplus.savings.interestandcontributions.adapter.in.graphql;

import com.solidariaplus.savings.interestandcontributions.adapter.config.InboundAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.in.GetInterestReconciliationUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.GetMemberDuesUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.IssueExtraordinaryDueUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.ListInterestRatesUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.SetInterestRateUseCase;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.arrears.ArrearsStatus;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import com.solidariaplus.savings.interestandcontributions.domain.dues.DueType;
import com.solidariaplus.savings.interestandcontributions.domain.dues.MinutesReference;
import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestRate;
import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestReconciliation;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

/** Operations of contracts/graphql/interest-and-contributions.graphql with their roles. */
@Controller
@InboundAdapter
public class ContributionsGraphQlController {

    public record DueView(
            UUID dueId,
            UUID memberId,
            DueType dueType,
            String period,
            LocalDate dueDate,
            long amount,
            long outstanding,
            String minutesNumber,
            LocalDate minutesDate) {}

    public record ArrearsView(boolean inArrears, int overdueDuesCount, long overdueAmount, LocalDate since) {}

    public record MemberDuesView(List<DueView> dues, long totalOutstanding, ArrearsView arrears) {}

    public record RateView(String productCode, BigDecimal annualRate, LocalDate effectiveFrom, OffsetDateTime setAt) {}

    public record ReconciliationView(
            String periodMonth,
            BigDecimal accrued,
            long credited,
            BigDecimal difference,
            BigDecimal tolerance,
            boolean withinTolerance) {}

    public record SetInterestRateInput(String productCode, BigDecimal annualRate, LocalDate effectiveFrom) {}

    public record IssueExtraordinaryDueInput(
            long amount, LocalDate dueDate, String minutesNumber, LocalDate minutesDate) {}

    public record IssuePayload(int issuedCount, int alreadyIssuedCount) {}

    private final GetMemberDuesUseCase memberDues;
    private final ListInterestRatesUseCase listRates;
    private final GetInterestReconciliationUseCase reconciliation;
    private final SetInterestRateUseCase setRate;
    private final IssueExtraordinaryDueUseCase issueDue;

    public ContributionsGraphQlController(
            GetMemberDuesUseCase memberDues,
            ListInterestRatesUseCase listRates,
            GetInterestReconciliationUseCase reconciliation,
            SetInterestRateUseCase setRate,
            IssueExtraordinaryDueUseCase issueDue) {
        this.memberDues = memberDues;
        this.listRates = listRates;
        this.reconciliation = reconciliation;
        this.setRate = setRate;
        this.issueDue = issueDue;
    }

    /** Only the member of the token: no argument selects another one (RF-04-12). */
    @QueryMapping
    @PreAuthorize("hasRole('MEMBER')")
    public MemberDuesView myDues(@AuthenticationPrincipal Jwt jwt) {
        String memberId = jwt.getClaimAsString("mid");
        if (memberId == null) {
            throw new AccessDeniedException("The token does not identify a member");
        }
        return view(memberDues.get(UUID.fromString(memberId)));
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('TELLER', 'BOARD')")
    public MemberDuesView dues(@Argument UUID memberId) {
        return view(memberDues.get(memberId));
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('BOARD', 'ACCOUNTANT')")
    public List<RateView> interestRates(@Argument String productCode) {
        return listRates.list(productCode).stream()
                .map(ContributionsGraphQlController::view)
                .toList();
    }

    @QueryMapping
    @PreAuthorize("hasRole('ACCOUNTANT')")
    public ReconciliationView interestReconciliation(@Argument String periodMonth) {
        InterestReconciliation result = reconciliation.reconcile(YearMonth.parse(periodMonth));
        return new ReconciliationView(
                result.periodMonth().toString(),
                result.accruedCents(),
                result.credited().cents(),
                result.differenceCents(),
                result.toleranceCents(),
                result.withinTolerance());
    }

    @MutationMapping
    @PreAuthorize("hasRole('BOARD')")
    public RateView setInterestRate(@Argument SetInterestRateInput input, @AuthenticationPrincipal Jwt jwt) {
        return view(setRate.set(new SetInterestRateUseCase.Command(
                input.productCode(), input.annualRate(), input.effectiveFrom(), jwt.getSubject())));
    }

    @MutationMapping
    @PreAuthorize("hasRole('BOARD')")
    public IssuePayload issueExtraordinaryDue(
            @Argument IssueExtraordinaryDueInput input, @AuthenticationPrincipal Jwt jwt) {
        IssueExtraordinaryDueUseCase.Result result = issueDue.issue(new IssueExtraordinaryDueUseCase.Command(
                MoneyCents.of(input.amount()),
                input.dueDate(),
                new MinutesReference(input.minutesNumber(), input.minutesDate()),
                jwt.getSubject()));
        return new IssuePayload(result.issued(), result.alreadyIssued());
    }

    private static MemberDuesView view(GetMemberDuesUseCase.MemberDues dues) {
        ArrearsStatus arrears = dues.arrears();
        return new MemberDuesView(
                dues.dues().stream().map(ContributionsGraphQlController::view).toList(),
                dues.totalOutstanding().cents(),
                new ArrearsView(
                        arrears.inArrears(),
                        arrears.overdueDuesCount(),
                        arrears.overdueAmount().cents(),
                        arrears.since()));
    }

    private static DueView view(Due due) {
        MinutesReference minutes = due.minutes();
        return new DueView(
                due.dueId(),
                due.memberId(),
                due.type(),
                due.period(),
                due.dueDate(),
                due.amount().cents(),
                due.outstanding().cents(),
                minutes == null ? null : minutes.number(),
                minutes == null ? null : minutes.date());
    }

    private static RateView view(InterestRate rate) {
        return new RateView(
                rate.productCode(),
                rate.annualRate(),
                rate.effectiveFrom(),
                rate.setAt().atOffset(ZoneOffset.UTC));
    }
}

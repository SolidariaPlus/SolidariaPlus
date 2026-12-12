package com.solidaria.savings.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.exception.SavingsApplicationException.Kind;
import com.solidaria.savings.application.port.in.AccountCommandUseCase.CommandOutcome;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.query.GetMovementStatusUseCase;
import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AccountCommandUseCaseImplTest {

    private static final String ACCOUNT = "11111111-1111-1111-1111-111111111111";
    private static final String MEMBER = "22222222-2222-2222-2222-222222222222";
    private static final String LOAN = "33333333-3333-3333-3333-333333333333";

    private CreditAccountUseCase credit;
    private DebitAccountUseCase debit;
    private PlaceHoldUseCase placeHold;
    private ReleaseHoldUseCase releaseHold;
    private GetMovementStatusUseCase movementStatus;
    private AccountProjectionPort projection;
    private AccountCommandUseCaseImpl useCase;

    @BeforeEach
    void setUp() {
        credit = mock(CreditAccountUseCase.class);
        debit = mock(DebitAccountUseCase.class);
        placeHold = mock(PlaceHoldUseCase.class);
        releaseHold = mock(ReleaseHoldUseCase.class);
        movementStatus = mock(GetMovementStatusUseCase.class);
        projection = mock(AccountProjectionPort.class);
        useCase = new AccountCommandUseCaseImpl(credit, debit, placeHold, releaseHold, movementStatus, projection);
        Instant now = Instant.now();
        when(projection.findByAccountId(ACCOUNT))
                .thenReturn(Optional.of(new AccountProjectionView(ACCOUNT, MEMBER, 0, 0, 0, "ACTIVE", 1, now, now)));
    }

    private void assertInvalid(Runnable call) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.VALIDATION_FAILED));
    }

    @Test
    void creditTakesTheMemberFromTheProjectionNotFromTheRequest() {
        when(credit.execute(any()))
                .thenReturn(new CreditAccountUseCase.CreditAccountResult("mv-1", ACCOUNT, "CREDITED", "ok"));

        CommandOutcome outcome = useCase.creditAccount(ACCOUNT, 500, "USD", null, "key-1", "actor");

        assertThat(outcome.id()).isEqualTo("mv-1");
        assertThat(outcome.amountMinorUnits()).isEqualTo(500);
        ArgumentCaptor<CreditAccountUseCase.CreditAccountCommand> sent =
                ArgumentCaptor.forClass(CreditAccountUseCase.CreditAccountCommand.class);
        verify(credit).execute(sent.capture());
        assertThat(sent.getValue().memberId()).isEqualTo(MEMBER);
        assertThat(sent.getValue().descriptionCode()).isEqualTo("UNSPECIFIED");
    }

    @Test
    void debitIsPassedToItsUseCase() {
        when(debit.execute(any()))
                .thenReturn(new DebitAccountUseCase.DebitAccountResult("mv-2", ACCOUNT, "DEBITED", "ok"));

        CommandOutcome outcome = useCase.debitAccount(ACCOUNT, 700, "USD", "FEE", "key-2", "actor");

        assertThat(outcome.status()).isEqualTo("DEBITED");
        assertThat(outcome.limitBreachPrevented()).isFalse();
    }

    @Test
    void rejectsInvalidAmountsKeysAndCurrencies() {
        assertInvalid(() -> useCase.creditAccount(ACCOUNT, 0, "USD", "D", "key", "a"));
        assertInvalid(() -> useCase.creditAccount(ACCOUNT, -5, "USD", "D", "key", "a"));
        assertInvalid(() -> useCase.creditAccount(ACCOUNT, 5, "USD", "D", null, "a"));
        assertInvalid(() -> useCase.creditAccount(ACCOUNT, 5, "USD", "D", " ", "a"));
        assertInvalid(() -> useCase.creditAccount(ACCOUNT, 5, "USD", "D", "k".repeat(101), "a"));
        assertInvalid(() -> useCase.creditAccount(ACCOUNT, 5, "US", "D", "key", "a"));
        assertInvalid(() -> useCase.debitAccount("not-a-uuid", 5, "USD", "D", "key", "a"));
        verify(credit, never()).execute(any());
    }

    @Test
    void anUnknownAccountIsNotFound() {
        when(projection.findByAccountId("44444444-4444-4444-4444-444444444444")).thenReturn(Optional.empty());

        assertThatThrownBy(
                        () -> useCase.creditAccount("44444444-4444-4444-4444-444444444444", 5, "USD", "D", "key", "a"))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.ACCOUNT_NOT_FOUND));
    }

    @Test
    void aCollateralHoldOfALoanUsesTheLoanAsHoldId() {
        when(placeHold.execute(any())).thenReturn(new PlaceHoldUseCase.PlaceHoldResult(LOAN, ACCOUNT, "HELD", "ok"));

        useCase.placeHold(ACCOUNT, 900, "USD", null, "COLLATERAL:" + LOAN, "key-3", "actor");

        ArgumentCaptor<PlaceHoldUseCase.PlaceHoldCommand> sent =
                ArgumentCaptor.forClass(PlaceHoldUseCase.PlaceHoldCommand.class);
        verify(placeHold).execute(sent.capture());
        assertThat(sent.getValue().holdId()).isEqualTo(LOAN);
        assertThat(sent.getValue().type()).isEqualTo(HoldType.COLLATERAL);
        assertThat(sent.getValue().amount()).isEqualTo(MoneyCents.of(900));
        assertThat(sent.getValue().expiresAt()).isAfter(Instant.parse("9000-01-01T00:00:00Z"));
    }

    @Test
    void aDisbursementHoldGetsAStableIdFromTheKey() {
        when(placeHold.execute(any())).thenReturn(new PlaceHoldUseCase.PlaceHoldResult("h", ACCOUNT, "HELD", "ok"));
        Instant expires = Instant.now().plusSeconds(60);

        useCase.placeHold(ACCOUNT, 900, "USD", expires, "DISBURSEMENT", "key-4", "actor");
        useCase.placeHold(ACCOUNT, 900, "USD", expires, "DISBURSEMENT", "key-4", "actor");

        ArgumentCaptor<PlaceHoldUseCase.PlaceHoldCommand> sent =
                ArgumentCaptor.forClass(PlaceHoldUseCase.PlaceHoldCommand.class);
        verify(placeHold, org.mockito.Mockito.times(2)).execute(sent.capture());
        assertThat(sent.getAllValues().get(0).holdId())
                .isEqualTo(sent.getAllValues().get(1).holdId());
        assertThat(sent.getValue().expiresAt()).isEqualTo(expires);
    }

    @Test
    void rejectsBadHoldReasons() {
        assertInvalid(() -> useCase.placeHold(ACCOUNT, 5, "USD", null, null, "key", "a"));
        assertInvalid(() -> useCase.placeHold(ACCOUNT, 5, "USD", null, " ", "key", "a"));
        assertInvalid(() -> useCase.placeHold(ACCOUNT, 5, "USD", null, "SOMETHING", "key", "a"));
        assertInvalid(() -> useCase.placeHold(ACCOUNT, 5, "USD", null, "DISBURSEMENT:" + LOAN, "key", "a"));
        assertInvalid(() -> useCase.placeHold(ACCOUNT, 5, "USD", null, "COLLATERAL:nope", "key", "a"));
    }

    @Test
    void releaseNeedsAValidHoldId() {
        when(releaseHold.execute(any()))
                .thenReturn(new ReleaseHoldUseCase.ReleaseHoldResult(LOAN, ACCOUNT, "RELEASED", "ok"));

        assertThat(useCase.releaseHold(ACCOUNT, LOAN, "key-5", "actor").status())
                .isEqualTo("RELEASED");
        assertInvalid(() -> useCase.releaseHold(ACCOUNT, "nope", "key-6", "actor"));
        assertInvalid(() -> useCase.releaseHold(ACCOUNT, null, "key-7", "actor"));
    }

    @Test
    void movementLookupAnswersEmptyWhenNothingWasRecorded() {
        when(movementStatus.execute(any()))
                .thenReturn(new GetMovementStatusUseCase.GetMovementStatusResult(
                        "key", "NOT_FOUND", null, null, false, null, null, null, null, null));

        assertThat(useCase.getMovementByIdempotencyKey("key")).isEmpty();
    }

    @Test
    void movementLookupReturnsTheStoredMovement() {
        Instant at = Instant.parse("2026-12-11T10:00:00Z");
        when(movementStatus.execute(any()))
                .thenReturn(new GetMovementStatusUseCase.GetMovementStatusResult(
                        "key", "FOUND", "MovementRecorded", "{}", true, "mv-1", ACCOUNT, "CREDITED", 450L, at));

        var found = useCase.getMovementByIdempotencyKey("key").orElseThrow();

        assertThat(found.movementId()).isEqualTo("mv-1");
        assertThat(found.amountMinorUnits()).isEqualTo(450);
        assertThat(found.recordedAt()).isEqualTo(at);
    }

    @Test
    void movementLookupToleratesAMissingAmount() {
        when(movementStatus.execute(any()))
                .thenReturn(new GetMovementStatusUseCase.GetMovementStatusResult(
                        "key", "FOUND", "x", "{}", true, "mv-1", ACCOUNT, "CREDITED", null, null));

        assertThat(useCase.getMovementByIdempotencyKey("key").orElseThrow().amountMinorUnits())
                .isZero();
    }
}

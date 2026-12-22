package com.solidaria.savings.application.command;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.CommandSupport;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.exception.SavingsApplicationException.Kind;
import com.solidaria.savings.application.port.in.AccountCommandUseCase;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.query.GetMovementStatusUseCase;
import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Validates what the transports send and hands each command to its use case. The member of the account is taken from
 * the projection, never from the request.
 */
@Service
public class AccountCommandUseCaseImpl implements AccountCommandUseCase {

    private static final Instant NO_EXPIRY =
            OffsetDateTime.of(9999, 12, 31, 0, 0, 0, 0, ZoneOffset.UTC).toInstant();

    private final CreditAccountUseCase credit;
    private final DebitAccountUseCase debit;
    private final PlaceHoldUseCase placeHold;
    private final ReleaseHoldUseCase releaseHold;
    private final GetMovementStatusUseCase movementStatus;
    private final AccountProjectionPort projection;

    public AccountCommandUseCaseImpl(
            CreditAccountUseCase credit,
            DebitAccountUseCase debit,
            PlaceHoldUseCase placeHold,
            ReleaseHoldUseCase releaseHold,
            GetMovementStatusUseCase movementStatus,
            AccountProjectionPort projection) {
        this.credit = credit;
        this.debit = debit;
        this.placeHold = placeHold;
        this.releaseHold = releaseHold;
        this.movementStatus = movementStatus;
        this.projection = projection;
    }

    @Override
    public CommandOutcome creditAccount(
            String accountId,
            long amountMinorUnits,
            String currencyCode,
            String descriptionCode,
            String idempotencyKey,
            String actorRef) {
        MoneyCents amount = positive(amountMinorUnits);
        requireKey(idempotencyKey);
        String memberId = memberOf(accountId);
        Instant now = Instant.now();
        CreditAccountUseCase.CreditAccountResult result = credit.execute(new CreditAccountUseCase.CreditAccountCommand(
                idempotencyKey,
                accountId,
                memberId,
                amount,
                currency(currencyCode),
                description(descriptionCode),
                now));
        return new CommandOutcome(
                result.movementId(), result.accountId(), result.status(), result.message(), amountMinorUnits, now);
    }

    @Override
    public CommandOutcome debitAccount(
            String accountId,
            long amountMinorUnits,
            String currencyCode,
            String descriptionCode,
            String idempotencyKey,
            String actorRef) {
        MoneyCents amount = positive(amountMinorUnits);
        requireKey(idempotencyKey);
        String memberId = memberOf(accountId);
        Instant now = Instant.now();
        DebitAccountUseCase.DebitAccountResult result = debit.execute(new DebitAccountUseCase.DebitAccountCommand(
                idempotencyKey,
                accountId,
                memberId,
                amount,
                currency(currencyCode),
                description(descriptionCode),
                now));
        return new CommandOutcome(
                result.movementId(), result.accountId(), result.status(), result.message(), amountMinorUnits, now);
    }

    @Override
    public CommandOutcome placeHold(
            String accountId,
            long amountMinorUnits,
            String currencyCode,
            Instant expiresAt,
            String reasonCode,
            String idempotencyKey,
            String actorRef) {
        MoneyCents amount = positive(amountMinorUnits);
        requireKey(idempotencyKey);
        if (reasonCode == null || reasonCode.isBlank()) {
            throw new SavingsApplicationException(Kind.VALIDATION_FAILED, "reason_code is required");
        }
        String[] parts = reasonCode.split(":", 2);
        HoldType type;
        try {
            type = HoldType.valueOf(parts[0]);
        } catch (IllegalArgumentException e) {
            throw new SavingsApplicationException(
                    Kind.VALIDATION_FAILED, "reason_code must start with DISBURSEMENT or COLLATERAL", e);
        }
        String holdId = CommandSupport.movementId(idempotencyKey);
        if (parts.length == 2) {
            if (type != HoldType.COLLATERAL) {
                throw new SavingsApplicationException(Kind.VALIDATION_FAILED, "Only a collateral hold can name a loan");
            }
            holdId = uuid(parts[1], "loan reference");
        }
        String memberId = memberOf(accountId);
        Instant now = Instant.now();
        PlaceHoldUseCase.PlaceHoldResult result = placeHold.execute(new PlaceHoldUseCase.PlaceHoldCommand(
                idempotencyKey,
                accountId,
                memberId,
                holdId,
                type,
                amount,
                expiresAt == null ? NO_EXPIRY : expiresAt,
                reasonCode,
                now));
        return new CommandOutcome(
                result.holdId(), result.accountId(), result.status(), result.message(), amountMinorUnits, now);
    }

    @Override
    public CommandOutcome releaseHold(String accountId, String holdId, String idempotencyKey, String actorRef) {
        requireKey(idempotencyKey);
        uuid(holdId, "hold id");
        String memberId = memberOf(accountId);
        Instant now = Instant.now();
        ReleaseHoldUseCase.ReleaseHoldResult result = releaseHold.execute(
                new ReleaseHoldUseCase.ReleaseHoldCommand(idempotencyKey, accountId, memberId, holdId, now));
        return new CommandOutcome(result.holdId(), result.accountId(), result.status(), result.message(), 0, now);
    }

    @Override
    public Optional<MovementLookup> getMovementByIdempotencyKey(String idempotencyKey) {
        requireKey(idempotencyKey);
        GetMovementStatusUseCase.GetMovementStatusResult result =
                movementStatus.execute(new GetMovementStatusUseCase.GetMovementStatusQuery(idempotencyKey));
        if (!result.found()) {
            return Optional.empty();
        }
        return Optional.of(new MovementLookup(
                result.movementId(),
                result.accountId(),
                result.outcome(),
                result.amountCents() == null ? 0 : result.amountCents(),
                result.recordedAt()));
    }

    private String memberOf(String accountId) {
        uuid(accountId, "account id");
        return projection
                .findByAccountId(accountId)
                .map(AccountProjectionView::memberId)
                .orElseThrow(() ->
                        new SavingsApplicationException(Kind.ACCOUNT_NOT_FOUND, "Account not found: " + accountId));
    }

    private static MoneyCents positive(long minorUnits) {
        if (minorUnits <= 0) {
            throw new SavingsApplicationException(Kind.VALIDATION_FAILED, "Amount must be positive");
        }
        return MoneyCents.of(minorUnits);
    }

    private static void requireKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 100) {
            throw new SavingsApplicationException(
                    Kind.VALIDATION_FAILED, "Idempotency key is required and at most 100 characters");
        }
    }

    private static String currency(String currencyCode) {
        if (currencyCode == null || currencyCode.length() != 3) {
            throw new SavingsApplicationException(Kind.VALIDATION_FAILED, "Currency code must have 3 letters");
        }
        return currencyCode;
    }

    private static String description(String descriptionCode) {
        return descriptionCode == null || descriptionCode.isBlank() ? "UNSPECIFIED" : descriptionCode;
    }

    private static String uuid(String value, String what) {
        try {
            return UUID.fromString(value).toString();
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new SavingsApplicationException(Kind.VALIDATION_FAILED, "Invalid " + what + ": " + value, e);
        }
    }
}

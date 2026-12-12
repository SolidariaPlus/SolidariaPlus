package com.solidaria.savings.adapter.in.grpc;

import com.solidaria.savings.application.port.in.AccountCommandUseCase;
import com.solidaria.savings.application.port.in.AccountCommandUseCase.CommandOutcome;
import com.solidaria.savings.contract.v1.CommandMetadata;
import com.solidaria.savings.contract.v1.CoreSavingsCommandServiceGrpc;
import com.solidaria.savings.contract.v1.CreditAccountRequest;
import com.solidaria.savings.contract.v1.CreditAccountResponse;
import com.solidaria.savings.contract.v1.DebitAccountRequest;
import com.solidaria.savings.contract.v1.DebitAccountResponse;
import com.solidaria.savings.contract.v1.GetMovementByIdempotencyKeyRequest;
import com.solidaria.savings.contract.v1.GetMovementByIdempotencyKeyResponse;
import com.solidaria.savings.contract.v1.HoldResult;
import com.solidaria.savings.contract.v1.MovementResult;
import com.solidaria.savings.contract.v1.PlaceHoldRequest;
import com.solidaria.savings.contract.v1.PlaceHoldResponse;
import com.solidaria.savings.contract.v1.ReleaseHoldRequest;
import com.solidaria.savings.contract.v1.ReleaseHoldResponse;
import io.grpc.stub.StreamObserver;
import java.time.Instant;
import java.util.function.Supplier;
import org.springframework.grpc.server.service.GrpcService;

/**
 * {@code CoreSavingsCommandService} of {@code contracts/proto/core_savings.proto}: the synchronous commands of MS-04,
 * MS-05 and the teller. It only translates; the rules live in the use cases. Every rejection becomes a gRPC status that
 * carries the {@code ErrorDetail} of the contract.
 */
@GrpcService
public class CoreSavingsGrpcService extends CoreSavingsCommandServiceGrpc.CoreSavingsCommandServiceImplBase {

    private final AccountCommandUseCase commands;

    public CoreSavingsGrpcService(AccountCommandUseCase commands) {
        this.commands = commands;
    }

    @Override
    public void creditAccount(CreditAccountRequest request, StreamObserver<CreditAccountResponse> observer) {
        reply(observer, () -> {
            CommandMetadata metadata = request.getMetadata();
            CommandOutcome outcome = commands.creditAccount(
                    metadata.getAccountId(),
                    request.getAmount().getMinorUnits(),
                    request.getAmount().getCurrencyCode(),
                    request.getDescriptionCode(),
                    metadata.getIdempotencyKey(),
                    metadata.getActorRef());
            rejectIfLimitBreach(outcome);
            return CreditAccountResponse.newBuilder()
                    .setMovement(movement(outcome, request.getAmount().getCurrencyCode()))
                    .build();
        });
    }

    @Override
    public void debitAccount(DebitAccountRequest request, StreamObserver<DebitAccountResponse> observer) {
        reply(observer, () -> {
            CommandMetadata metadata = request.getMetadata();
            CommandOutcome outcome = commands.debitAccount(
                    metadata.getAccountId(),
                    request.getAmount().getMinorUnits(),
                    request.getAmount().getCurrencyCode(),
                    request.getDescriptionCode(),
                    metadata.getIdempotencyKey(),
                    metadata.getActorRef());
            rejectIfLimitBreach(outcome);
            return DebitAccountResponse.newBuilder()
                    .setMovement(movement(outcome, request.getAmount().getCurrencyCode()))
                    .build();
        });
    }

    @Override
    public void getMovementByIdempotencyKey(
            GetMovementByIdempotencyKeyRequest request, StreamObserver<GetMovementByIdempotencyKeyResponse> observer) {
        reply(observer, () -> {
            AccountCommandUseCase.MovementLookup found = commands.getMovementByIdempotencyKey(
                            request.getIdempotencyKey())
                    .orElseThrow(() ->
                            GrpcErrors.notFound("No movement for the idempotency key " + request.getIdempotencyKey()));
            MovementResult.Builder movement = MovementResult.newBuilder()
                    .setMovementId(found.movementId() == null ? "" : found.movementId())
                    .setAccountId(found.accountId() == null ? "" : found.accountId())
                    .setAmount(GrpcErrors.money(found.amountMinorUnits(), "USD"));
            if (found.recordedAt() != null) {
                movement.setRecordedAt(GrpcErrors.timestamp(found.recordedAt()));
            }
            return GetMovementByIdempotencyKeyResponse.newBuilder()
                    .setMovement(movement)
                    .build();
        });
    }

    @Override
    public void placeHold(PlaceHoldRequest request, StreamObserver<PlaceHoldResponse> observer) {
        reply(observer, () -> {
            CommandMetadata metadata = request.getMetadata();
            Instant expiresAt = request.hasExpiresAt() ? GrpcErrors.instant(request.getExpiresAt()) : null;
            CommandOutcome outcome = commands.placeHold(
                    metadata.getAccountId(),
                    request.getAmount().getMinorUnits(),
                    request.getAmount().getCurrencyCode(),
                    expiresAt,
                    request.getReasonCode(),
                    metadata.getIdempotencyKey(),
                    metadata.getActorRef());
            return PlaceHoldResponse.newBuilder()
                    .setHold(hold(outcome, request.getAmount().getCurrencyCode(), expiresAt))
                    .build();
        });
    }

    @Override
    public void releaseHold(ReleaseHoldRequest request, StreamObserver<ReleaseHoldResponse> observer) {
        reply(observer, () -> {
            CommandMetadata metadata = request.getMetadata();
            CommandOutcome outcome = commands.releaseHold(
                    metadata.getAccountId(), request.getHoldId(), metadata.getIdempotencyKey(), metadata.getActorRef());
            return ReleaseHoldResponse.newBuilder()
                    .setHold(hold(outcome, "USD", null))
                    .build();
        });
    }

    private static void rejectIfLimitBreach(CommandOutcome outcome) {
        if (outcome.limitBreachPrevented()) {
            throw GrpcErrors.limitBreach(outcome.message());
        }
    }

    private static MovementResult movement(CommandOutcome outcome, String currencyCode) {
        return MovementResult.newBuilder()
                .setMovementId(outcome.id())
                .setAccountId(outcome.accountId())
                .setAmount(GrpcErrors.money(outcome.amountMinorUnits(), currencyCode))
                .setRecordedAt(GrpcErrors.timestamp(outcome.recordedAt()))
                .build();
    }

    private static HoldResult hold(CommandOutcome outcome, String currencyCode, Instant expiresAt) {
        HoldResult.Builder hold = HoldResult.newBuilder()
                .setHoldId(outcome.id())
                .setAccountId(outcome.accountId() == null ? "" : outcome.accountId())
                .setAmount(GrpcErrors.money(outcome.amountMinorUnits(), currencyCode));
        if (expiresAt != null) {
            hold.setExpiresAt(GrpcErrors.timestamp(expiresAt));
        }
        return hold.build();
    }

    private static <T> void reply(StreamObserver<T> observer, Supplier<T> handler) {
        T response;
        try {
            response = handler.get();
        } catch (RuntimeException failure) {
            observer.onError(GrpcErrors.toStatus(failure));
            return;
        }
        observer.onNext(response);
        observer.onCompleted();
    }
}

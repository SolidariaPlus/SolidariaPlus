package com.solidariaplus.tellertreasury.tellertransactions.adapter.output;

import com.google.protobuf.Any;
import com.google.rpc.Code;
import com.solidaria.savings.contract.v1.CommandMetadata;
import com.solidaria.savings.contract.v1.CoreSavingsCommandServiceGrpc;
import com.solidaria.savings.contract.v1.CreditAccountRequest;
import com.solidaria.savings.contract.v1.CreditAccountResponse;
import com.solidaria.savings.contract.v1.DebitAccountRequest;
import com.solidaria.savings.contract.v1.DebitAccountResponse;
import com.solidaria.savings.contract.v1.ErrorCode;
import com.solidaria.savings.contract.v1.ErrorDetail;
import com.solidaria.savings.contract.v1.GetMovementByIdempotencyKeyRequest;
import com.solidaria.savings.contract.v1.GetMovementByIdempotencyKeyResponse;
import com.solidaria.savings.contract.v1.MovementResult;
import com.solidariaplus.savings.interestandcontributions.contract.v1.ContributionsServiceGrpc;
import com.solidariaplus.savings.interestandcontributions.contract.v1.DueType;
import com.solidariaplus.savings.interestandcontributions.contract.v1.GetOutstandingDuesRequest;
import com.solidariaplus.savings.interestandcontributions.contract.v1.OutstandingDue;
import com.solidariaplus.savings.interestandcontributions.contract.v1.OutstandingDues;
import ec.solidariaplus.loans.portfolio.contract.v1.AmountPayable;
import ec.solidariaplus.loans.portfolio.contract.v1.GetAmountPayableRequest;
import ec.solidariaplus.loans.portfolio.contract.v1.LoanPayable;
import ec.solidariaplus.loans.portfolio.contract.v1.PortfolioServiceGrpc;
import io.grpc.Metadata;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.ServerInterceptors;
import io.grpc.Status;
import io.grpc.protobuf.StatusProto;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** MS-03, MS-04 and MS-07 in one server. */
final class FakeServices implements ServerInterceptor {

    enum Savings {
        RECORD,
        REJECT,
        /** As MS-03 does with a command that carries no user token. */
        NO_USER,
        /** Records the movement but answers after the deadline. */
        ANSWER_LATE
    }

    final Map<String, String> movements = new ConcurrentHashMap<>();
    final List<String> commands = new CopyOnWriteArrayList<>();
    final List<Metadata> headers = new CopyOnWriteArrayList<>();
    volatile Savings savings = Savings.RECORD;
    volatile boolean displayDown;

    private final Server server;

    FakeServices() {
        try {
            server = ServerBuilder.forPort(0)
                    .addService(ServerInterceptors.intercept(new CoreSavings(), this))
                    .addService(new Contributions())
                    .addService(new Portfolio())
                    .build()
                    .start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    String address() {
        return "localhost:" + server.getPort();
    }

    void stop() {
        server.shutdownNow();
    }

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call, Metadata metadata, ServerCallHandler<ReqT, RespT> next) {
        headers.add(metadata);
        return next.startCall(call, metadata);
    }

    private final class CoreSavings extends CoreSavingsCommandServiceGrpc.CoreSavingsCommandServiceImplBase {

        @Override
        public void creditAccount(CreditAccountRequest request, StreamObserver<CreditAccountResponse> observer) {
            apply(
                    "CREDIT",
                    request.getMetadata(),
                    observer,
                    movement -> CreditAccountResponse.newBuilder()
                            .setMovement(movement)
                            .build());
        }

        @Override
        public void debitAccount(DebitAccountRequest request, StreamObserver<DebitAccountResponse> observer) {
            apply(
                    "DEBIT",
                    request.getMetadata(),
                    observer,
                    movement -> DebitAccountResponse.newBuilder()
                            .setMovement(movement)
                            .build());
        }

        @Override
        public void getMovementByIdempotencyKey(
                GetMovementByIdempotencyKeyRequest request,
                StreamObserver<GetMovementByIdempotencyKeyResponse> observer) {
            String movement = movements.get(request.getIdempotencyKey());
            if (movement == null) {
                observer.onError(Status.NOT_FOUND.asRuntimeException());
                return;
            }
            observer.onNext(GetMovementByIdempotencyKeyResponse.newBuilder()
                    .setMovement(MovementResult.newBuilder().setMovementId(movement))
                    .build());
            observer.onCompleted();
        }

        private <T> void apply(
                String kind,
                CommandMetadata metadata,
                StreamObserver<T> observer,
                java.util.function.Function<MovementResult, T> response) {
            commands.add(kind + " " + metadata.getIdempotencyKey());
            if (savings == Savings.NO_USER) {
                observer.onError(Status.UNAUTHENTICATED.asRuntimeException());
                return;
            }
            if (savings == Savings.REJECT) {
                observer.onError(StatusProto.toStatusRuntimeException(com.google.rpc.Status.newBuilder()
                        .setCode(Code.FAILED_PRECONDITION_VALUE)
                        .addDetails(Any.pack(ErrorDetail.newBuilder()
                                .setCode(ErrorCode.ERROR_CODE_INSUFFICIENT_FUNDS)
                                .build()))
                        .build()));
                return;
            }
            String movement = movements.computeIfAbsent(
                    metadata.getIdempotencyKey(), key -> UUID.randomUUID().toString());
            if (savings == Savings.ANSWER_LATE) {
                return;
            }
            observer.onNext(response.apply(
                    MovementResult.newBuilder().setMovementId(movement).build()));
            observer.onCompleted();
        }
    }

    private final class Contributions extends ContributionsServiceGrpc.ContributionsServiceImplBase {

        @Override
        public void getOutstandingDues(GetOutstandingDuesRequest request, StreamObserver<OutstandingDues> observer) {
            if (displayDown) {
                observer.onError(Status.UNAVAILABLE.asRuntimeException());
                return;
            }
            observer.onNext(OutstandingDues.newBuilder()
                    .setMemberId(request.getMemberId())
                    .addDues(OutstandingDue.newBuilder()
                            .setDueId(UUID.randomUUID().toString())
                            .setDueType(DueType.DUE_TYPE_ORDINARY)
                            .setPeriod("2026-11")
                            .setDueDate("2026-11-05")
                            .setOutstandingCents(500))
                    .setTotalOutstandingCents(500)
                    .build());
            observer.onCompleted();
        }
    }

    private final class Portfolio extends PortfolioServiceGrpc.PortfolioServiceImplBase {

        @Override
        public void getAmountPayable(GetAmountPayableRequest request, StreamObserver<AmountPayable> observer) {
            if (displayDown) {
                observer.onError(Status.UNAVAILABLE.asRuntimeException());
                return;
            }
            observer.onNext(AmountPayable.newBuilder()
                    .setMemberId(request.getMemberId())
                    .addLoans(LoanPayable.newBuilder()
                            .setLoanId(UUID.randomUUID().toString())
                            .setPayableTodayCents(10662)
                            .setPayoffCents(90000)
                            .setNextDueDate("2026-12-05"))
                    .build());
            observer.onCompleted();
        }
    }
}

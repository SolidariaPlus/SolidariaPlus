package com.solidaria.savings.adapter.in.grpc;

import com.solidaria.savings.application.query.GetClosingBalanceSnapshotsUseCase;
import com.solidaria.savings.application.query.GetSettlementPositionUseCase;
import com.solidaria.savings.contract.v1.ClosingBalanceSnapshot;
import com.solidaria.savings.contract.v1.CoreSavingsQueryServiceGrpc;
import com.solidaria.savings.contract.v1.GetClosingBalanceSnapshotsRequest;
import com.solidaria.savings.contract.v1.GetClosingBalanceSnapshotsResponse;
import com.solidaria.savings.contract.v1.GetSettlementPositionRequest;
import com.solidaria.savings.contract.v1.GetSettlementPositionResponse;
import com.solidaria.savings.contract.v1.SettlementPosition;
import io.grpc.stub.StreamObserver;
import java.time.Instant;
import java.util.function.Supplier;
import org.springframework.grpc.server.service.GrpcService;

/**
 * {@code CoreSavingsQueryService}: closing balances for MS-04 (RF-03-09) and the settlement position for the
 * withdrawal of a member in MS-01 (RF-03-10).
 */
@GrpcService
public class CoreSavingsQueryGrpcService extends CoreSavingsQueryServiceGrpc.CoreSavingsQueryServiceImplBase {

    private final GetSettlementPositionUseCase settlementPosition;
    private final GetClosingBalanceSnapshotsUseCase snapshots;

    public CoreSavingsQueryGrpcService(
            GetSettlementPositionUseCase settlementPosition, GetClosingBalanceSnapshotsUseCase snapshots) {
        this.settlementPosition = settlementPosition;
        this.snapshots = snapshots;
    }

    @Override
    public void getClosingBalanceSnapshots(
            GetClosingBalanceSnapshotsRequest request, StreamObserver<GetClosingBalanceSnapshotsResponse> observer) {
        reply(observer, () -> {
            GetClosingBalanceSnapshotsResponse.Builder response = GetClosingBalanceSnapshotsResponse.newBuilder();
            snapshots
                    .executeAll(
                            request.getAccountId(),
                            request.hasFrom() ? GrpcErrors.instant(request.getFrom()) : Instant.EPOCH,
                            request.hasTo() ? GrpcErrors.instant(request.getTo()) : Instant.now())
                    .forEach(snapshot -> response.addSnapshots(ClosingBalanceSnapshot.newBuilder()
                            .setAccountId(request.getAccountId())
                            .setBalance(GrpcErrors.money(
                                    snapshot.closingBalance().minorUnits(),
                                    snapshot.closingBalance().currencyCode()))
                            .setClosedAt(GrpcErrors.timestamp(snapshot.closedAt()))));
            return response.build();
        });
    }

    @Override
    public void getSettlementPosition(
            GetSettlementPositionRequest request, StreamObserver<GetSettlementPositionResponse> observer) {
        reply(observer, () -> {
            GetSettlementPositionUseCase.SettlementPositionDto position =
                    settlementPosition.execute(new GetSettlementPositionUseCase.GetSettlementPositionQuery(
                            request.getAccountId(), request.hasAsOf() ? GrpcErrors.instant(request.getAsOf()) : null));
            return GetSettlementPositionResponse.newBuilder()
                    .setPosition(SettlementPosition.newBuilder()
                            .setAccountId(position.accountId())
                            .setAvailableBalance(GrpcErrors.money(
                                    position.availableBalance().minorUnits(),
                                    position.availableBalance().currencyCode()))
                            .setHeldBalance(GrpcErrors.money(
                                    position.heldBalance().minorUnits(),
                                    position.heldBalance().currencyCode()))
                            .setAsOf(GrpcErrors.timestamp(position.asOf())))
                    .build();
        });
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

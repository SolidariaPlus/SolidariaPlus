package com.solidaria.savings.adapter.in.grpc;

import com.solidaria.savings.application.port.in.AccountCommandUseCase;
import com.solidaria.savings.application.port.in.AccountQueryUseCase;
import com.solidaria.savings.application.port.in.ClosingBalanceSnapshotUseCase;

public class CoreSavingsGrpcService {

    private final AccountCommandUseCase commandUseCase;
    private final AccountQueryUseCase queryUseCase;
    private final ClosingBalanceSnapshotUseCase snapshotUseCase;

    public CoreSavingsGrpcService(
            AccountCommandUseCase commandUseCase,
            AccountQueryUseCase queryUseCase,
            ClosingBalanceSnapshotUseCase snapshotUseCase) {
        this.commandUseCase = commandUseCase;
        this.queryUseCase = queryUseCase;
        this.snapshotUseCase = snapshotUseCase;
    }
}

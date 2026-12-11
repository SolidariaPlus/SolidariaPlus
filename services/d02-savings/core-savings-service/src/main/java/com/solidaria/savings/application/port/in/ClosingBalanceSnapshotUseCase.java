package com.solidaria.savings.application.port.in;

import com.solidaria.savings.domain.ClosingBalanceSnapshot;
import java.time.Instant;
import java.util.List;

public interface ClosingBalanceSnapshotUseCase {

    List<ClosingBalanceSnapshot> getClosingBalanceSnapshots(String accountId, Instant from, Instant to);
}

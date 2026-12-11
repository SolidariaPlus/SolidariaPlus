package com.solidaria.savings.application.query;

import com.solidaria.savings.application.port.in.ClosingBalanceSnapshotUseCase;
import com.solidaria.savings.domain.ClosingBalanceSnapshot;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ClosingBalanceSnapshotUseCaseImpl implements ClosingBalanceSnapshotUseCase {

    @Override
    public List<ClosingBalanceSnapshot> getClosingBalanceSnapshots(String accountId, Instant from, Instant to) {
        throw new UnsupportedOperationException("Not implemented in scaffold");
    }
}

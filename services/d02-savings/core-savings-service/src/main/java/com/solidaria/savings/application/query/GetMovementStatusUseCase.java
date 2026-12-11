package com.solidaria.savings.application.query;

import com.solidaria.savings.application.port.out.IdempotencyStorePort;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use case to retrieve movement status by idempotency key.
 *
 * <p>ADR-023: Idempotency key lookup for prior movement outcome.
 */
@Service
public class GetMovementStatusUseCase {

    private final IdempotencyStorePort idempotencyStore;

    public GetMovementStatusUseCase(IdempotencyStorePort idempotencyStore) {
        this.idempotencyStore = idempotencyStore;
    }

    public record GetMovementStatusQuery(String idempotencyKey) {}

    public record GetMovementStatusResult(
            String idempotencyKey, String status, String responseType, String serializedResponse, boolean found) {}

    @Transactional(readOnly = true)
    public GetMovementStatusResult execute(GetMovementStatusQuery query) {
        var record = idempotencyStore.get(query.idempotencyKey());

        if (record.isEmpty() || record.get().isExpired(Instant.now())) {
            return new GetMovementStatusResult(query.idempotencyKey(), "NOT_FOUND", null, null, false);
        }

        return new GetMovementStatusResult(
                query.idempotencyKey(),
                "FOUND",
                record.get().responseType(),
                record.get().serializedResponse(),
                true);
    }

    private java.time.Instant now() {
        return java.time.Instant.now();
    }
}

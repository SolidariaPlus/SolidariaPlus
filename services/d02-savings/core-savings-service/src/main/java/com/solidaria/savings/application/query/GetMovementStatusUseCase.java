package com.solidaria.savings.application.query;

import com.solidaria.savings.application.IdempotencyRecord;
import com.solidaria.savings.application.StoredResponse;
import com.solidaria.savings.application.port.output.IdempotencyStorePort;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finds the outcome of an earlier command by its idempotency key (ADR-023), so a client that lost the answer can
 * learn what happened without repeating the command.
 */
@Service
public class GetMovementStatusUseCase {

    private final IdempotencyStorePort idempotencyStore;

    public GetMovementStatusUseCase(IdempotencyStorePort idempotencyStore) {
        this.idempotencyStore = idempotencyStore;
    }

    public record GetMovementStatusQuery(String idempotencyKey) {}

    /**
     * {@code outcome} is the status the command ended with ({@code CREDITED}, {@code LIMIT_BREACH_PREVENTED}, ...).
     * It and the fields after {@code found} are null when nothing was found.
     */
    public record GetMovementStatusResult(
            String idempotencyKey,
            String status,
            String responseType,
            String serializedResponse,
            boolean found,
            String movementId,
            String accountId,
            String outcome,
            Long amountCents,
            Instant recordedAt) {}

    @Transactional(readOnly = true)
    public GetMovementStatusResult execute(GetMovementStatusQuery query) {
        Optional<IdempotencyRecord> record = idempotencyStore.get(query.idempotencyKey());
        if (record.isEmpty() || record.get().isExpired(Instant.now())) {
            return new GetMovementStatusResult(
                    query.idempotencyKey(), "NOT_FOUND", null, null, false, null, null, null, null, null);
        }
        IdempotencyRecord found = record.get();
        Optional<StoredResponse> response = StoredResponse.fromJson(found.serializedResponse());
        return new GetMovementStatusResult(
                query.idempotencyKey(),
                "FOUND",
                found.responseType(),
                found.serializedResponse(),
                true,
                response.map(StoredResponse::movementId).orElse(null),
                response.map(StoredResponse::accountId).orElse(null),
                response.map(StoredResponse::status).orElse(null),
                response.map(StoredResponse::amountCents).orElse(null),
                found.createdAt());
    }
}

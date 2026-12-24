package com.solidaria.savings.application.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.IdempotencyRecord;
import com.solidaria.savings.application.port.output.IdempotencyStorePort;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GetMovementStatusUseCaseTest {

    private IdempotencyStorePort idempotencyStore;
    private GetMovementStatusUseCase useCase;

    private static final Instant NOW = Instant.now();

    @BeforeEach
    void setUp() {
        idempotencyStore = mock(IdempotencyStorePort.class);
        useCase = new GetMovementStatusUseCase(idempotencyStore);
    }

    @Test
    void returnsFoundWhenIdempotencyKeyExists() {
        GetMovementStatusUseCase.GetMovementStatusQuery query =
                new GetMovementStatusUseCase.GetMovementStatusQuery("idem-1");

        IdempotencyRecord record = new IdempotencyRecord(
                "idem-1", "member-1", "MovementRecorded", "{\"movementId\":\"mv-1\"}", NOW, NOW.plusSeconds(3600));
        when(idempotencyStore.get("idem-1")).thenReturn(Optional.of(record));

        GetMovementStatusUseCase.GetMovementStatusResult result = useCase.execute(query);

        assertThat(result.found()).isTrue();
        assertThat(result.status()).isEqualTo("FOUND");
        assertThat(result.responseType()).isEqualTo("MovementRecorded");
    }

    @Test
    void returnsNotFoundWhenKeyMissing() {
        GetMovementStatusUseCase.GetMovementStatusQuery query =
                new GetMovementStatusUseCase.GetMovementStatusQuery("idem-1");

        when(idempotencyStore.get("idem-1")).thenReturn(Optional.empty());

        GetMovementStatusUseCase.GetMovementStatusResult result = useCase.execute(query);

        assertThat(result.found()).isFalse();
        assertThat(result.status()).isEqualTo("NOT_FOUND");
    }
}

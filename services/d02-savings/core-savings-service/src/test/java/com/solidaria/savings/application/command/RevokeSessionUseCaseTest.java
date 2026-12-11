package com.solidaria.savings.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.solidaria.savings.application.port.out.RevokedSessionPort;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RevokeSessionUseCaseTest {

    private RevokedSessionPort revokedSessionPort;
    private RevokeSessionUseCase useCase;

    @BeforeEach
    void setUp() {
        revokedSessionPort = mock(RevokedSessionPort.class);
        useCase = new RevokeSessionUseCase(revokedSessionPort);
    }

    @Test
    void revokesSessionWithTTL() {
        RevokeSessionUseCase.RevokeSessionCommand command = new RevokeSessionUseCase.RevokeSessionCommand("session-1");

        RevokeSessionUseCase.RevokeSessionResult result = useCase.execute(command);

        assertThat(result.sessionId()).isEqualTo("session-1");
        assertThat(result.status()).isEqualTo("REVOKED");
        assertThat(result.expiresAt()).isAfter(Instant.now());
        verify(revokedSessionPort).save("session-1", result.expiresAt());
    }
}

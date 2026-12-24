package com.solidaria.savings.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.solidaria.savings.application.port.output.RevokedSessionPort;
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

    @Test
    void revokingAllSessionsOfASubjectKeepsTheRevocationTime() {
        Instant revokedAt = Instant.now().minusSeconds(60);

        var result = useCase.execute(RevokeSessionUseCase.RevokeSessionCommand.allSessionsOf("user-1", revokedAt));

        assertThat(result.status()).isEqualTo("REVOKED");
        verify(revokedSessionPort).saveSubject("user-1", revokedAt, revokedAt.plus(RevokeSessionUseCase.TTL));
    }

    @Test
    void aRevocationOlderThanTheTokenLifetimeIsNotStored() {
        Instant old = Instant.now().minusSeconds(3_600);

        var result = useCase.execute(new RevokeSessionUseCase.RevokeSessionCommand("session-2", old));

        assertThat(result.status()).isEqualTo("EXPIRED");
        verify(revokedSessionPort, org.mockito.Mockito.never())
                .save(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }
}

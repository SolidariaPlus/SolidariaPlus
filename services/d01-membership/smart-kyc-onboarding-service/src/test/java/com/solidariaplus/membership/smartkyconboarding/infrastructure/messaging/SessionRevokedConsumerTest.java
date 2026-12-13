package com.solidariaplus.membership.smartkyconboarding.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.solidariaplus.membership.smartkyconboarding.application.command.RevokeSessionCommand;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.RevokeSessionUseCase;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class SessionRevokedConsumerTest {
    private static final String VALID_EVENT = """
            {
              "specversion":"1.0",
              "id":"0193a1e0-0a01-7b2c-8d3e-4f5a6b7c8d01",
              "source":"/services/identity-access-service",
              "type":"ec.solidariaplus.identity.SessionRevoked.v1",
              "subject":"0192e7d1-5a6b-7c8d-9e0f-1a2b3c4d5e71",
              "time":"2026-11-25T15:20:00Z",
              "datacontenttype":"application/json",
              "dataschema":"urn:solidariaplus:schema:identity:SessionRevoked:v1",
              "correlationid":"0193a1b2-4c5d-7e6f-8a9b-0c1d2e3f4a74",
              "data":{
                "subject":"0192e7d1-5a6b-7c8d-9e0f-1a2b3c4d5e71",
                "sessionId":"0193a1d0-2222-7aaa-8bbb-ccccdddd0002",
                "scope":"SESSION",
                "reason":"SIGN_OUT",
                "revokedAt":"2026-11-25T15:20:00Z",
                "tokensExpireBy":"2026-11-25T15:30:00Z"
              }
            }
            """;

    @Test
    void validatesEventAndRoutesDuplicateDeliveriesThroughIdempotentApplicationPort() {
        RevokeSessionUseCase useCase = mock(RevokeSessionUseCase.class);
        SessionRevokedConsumer consumer =
                new SessionRevokedConsumer(JsonMapper.builder().build(), useCase);

        consumer.consume(VALID_EVENT);
        consumer.consume(VALID_EVENT);

        org.mockito.Mockito.verify(useCase, org.mockito.Mockito.times(2))
                .revoke(org.mockito.ArgumentMatchers.any(RevokeSessionCommand.class));
        RevokeSessionCommand parsed = consumer.parse(VALID_EVENT);
        assertThat(parsed.scope()).isEqualTo("SESSION");
        assertThat(parsed.tokensExpireBy()).isAfter(parsed.revokedAt());
    }

    @Test
    void invalidCloudEventIsRejectedBeforeApplicationPort() {
        RevokeSessionUseCase useCase = mock(RevokeSessionUseCase.class);
        SessionRevokedConsumer consumer =
                new SessionRevokedConsumer(JsonMapper.builder().build(), useCase);

        assertThatThrownBy(
                        () -> consumer.consume(VALID_EVENT.replace("\"scope\":\"SESSION\"", "\"scope\":\"UNKNOWN\"")))
                .isInstanceOf(SessionRevokedConsumer.InvalidSessionRevocationEventException.class);

        verifyNoInteractions(useCase);
    }
}

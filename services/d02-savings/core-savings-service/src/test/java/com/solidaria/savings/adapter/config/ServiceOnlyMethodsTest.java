package com.solidaria.savings.adapter.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

import com.solidaria.savings.contract.v1.CoreSavingsCommandServiceGrpc;
import com.solidaria.savings.contract.v1.CoreSavingsQueryServiceGrpc;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/** Only the reads of background jobs are open without a user token. */
@SuppressWarnings("unchecked")
class ServiceOnlyMethodsTest {

    private final JwtDecoder decoder = mock(JwtDecoder.class);

    @Test
    void theLookupAndTheClosingBalancesNeedNoUserToken() {
        assertThat(startsWithoutUser(CoreSavingsCommandServiceGrpc.getGetMovementByIdempotencyKeyMethod()))
                .isTrue();
        assertThat(startsWithoutUser(CoreSavingsQueryServiceGrpc.getListClosingBalancesMethod()))
                .isTrue();
    }

    @Test
    void movingMoneyStillNeedsTheUserToken() {
        assertThat(startsWithoutUser(CoreSavingsCommandServiceGrpc.getCreditAccountMethod()))
                .isFalse();
        assertThat(startsWithoutUser(CoreSavingsCommandServiceGrpc.getDebitAccountMethod()))
                .isFalse();
    }

    private <Q, R> boolean startsWithoutUser(MethodDescriptor<Q, R> method) {
        ObjectProvider<JwtDecoder> decoders = mock(ObjectProvider.class);
        when(decoders.getIfAvailable()).thenReturn(decoder);
        when(decoder.decode("service-token"))
                .thenReturn(Jwt.withTokenValue("service-token")
                        .header("alg", "ES256")
                        .claim("scope", "savings.command")
                        .build());
        ServerCall<Q, R> call = mock(ServerCall.class);
        ServerCallHandler<Q, R> handler = mock(ServerCallHandler.class);
        when(call.getMethodDescriptor()).thenReturn(method);
        Metadata headers = new Metadata();
        headers.put(Metadata.Key.of("Authorization", Metadata.ASCII_STRING_MARSHALLER), "Bearer service-token");

        new SecurityConfig()
                .dualTokenServerInterceptor(decoders, mock(ObjectProvider.class), "savings.command")
                .interceptCall(call, headers, handler);

        return !mockingDetails(handler).getInvocations().isEmpty();
    }
}

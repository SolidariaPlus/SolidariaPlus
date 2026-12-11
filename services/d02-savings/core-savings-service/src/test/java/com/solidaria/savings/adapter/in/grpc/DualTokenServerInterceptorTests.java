package com.solidaria.savings.adapter.in.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.Status;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

@SuppressWarnings("unchecked")
class DualTokenServerInterceptorTests {
    private final JwtDecoder decoder = mock(JwtDecoder.class);
    private final ServerCall<String, String> call = mock(ServerCall.class);
    private final ServerCallHandler<String, String> next = mock(ServerCallHandler.class);
    private final DualTokenServerInterceptor interceptor = new DualTokenServerInterceptor(decoder, "savings.command");

    @BeforeEach
    void setUp() {
        when(decoder.decode("service-token")).thenReturn(jwt("service-token", "savings.command reports.read"));
        when(next.startCall(any(), any())).thenReturn(new ServerCall.Listener<>() {});
    }

    @Test
    void rejectsMissingServiceOrUserToken() {
        interceptor.interceptCall(call, new Metadata(), next);

        assertClosedWith(Status.Code.UNAUTHENTICATED);
        verify(next, never()).startCall(any(), any());
    }

    @Test
    void rejectsInvalidServiceToken() {
        Metadata headers = headers("invalid-token", "user-token");
        when(decoder.decode("invalid-token")).thenThrow(new JwtException("invalid"));

        interceptor.interceptCall(call, headers, next);

        assertClosedWith(Status.Code.UNAUTHENTICATED);
        verify(next, never()).startCall(any(), any());
    }

    @Test
    void rejectsServiceTokenWithoutRequiredScope() {
        Metadata headers = headers("service-token", "user-token");
        when(decoder.decode("service-token")).thenReturn(jwt("service-token", "reports.read"));

        interceptor.interceptCall(call, headers, next);

        assertClosedWith(Status.Code.PERMISSION_DENIED);
        verify(next, never()).startCall(any(), any());
    }

    @Test
    void forwardsCallsWhenBothTokensAreValidAndServiceScopeIsPresent() {
        Metadata headers = headers("service-token", "user-token");

        interceptor.interceptCall(call, headers, next);

        verify(next).startCall(call, headers);
    }

    private static Metadata headers(String serviceToken, String userToken) {
        Metadata headers = new Metadata();
        headers.put(DualTokenServerInterceptor.AUTHORIZATION, "Bearer " + serviceToken);
        headers.put(DualTokenServerInterceptor.USER_TOKEN, userToken);
        return headers;
    }

    private static Jwt jwt(String token, String scope) {
        return Jwt.withTokenValue(token)
                .header("alg", "ES256")
                .subject("opaque-subject")
                .claim("scope", scope)
                .build();
    }

    private void assertClosedWith(Status.Code expectedCode) {
        ArgumentCaptor<Status> status = ArgumentCaptor.forClass(Status.class);
        verify(call).close(status.capture(), any());
        assertThat(status.getValue().getCode()).isEqualTo(expectedCode);
    }
}

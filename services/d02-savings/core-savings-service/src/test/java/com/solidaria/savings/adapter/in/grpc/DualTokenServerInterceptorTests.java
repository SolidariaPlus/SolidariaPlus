package com.solidaria.savings.adapter.in.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.port.output.RevokedSessionPort;
import com.solidaria.savings.contract.v1.CoreSavingsQueryServiceGrpc;
import com.solidaria.savings.contract.v1.ListClosingBalancesRequest;
import com.solidaria.savings.contract.v1.ListClosingBalancesResponse;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.Status;
import java.time.Instant;
import java.util.Set;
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
    private final RevokedSessionPort revoked = mock(RevokedSessionPort.class);
    private final DualTokenServerInterceptor interceptor =
            new DualTokenServerInterceptor(decoder, "savings.command", revoked);

    @BeforeEach
    void setUp() {
        when(decoder.decode("service-token")).thenReturn(jwt("service-token", "savings.command reports.read"));
        when(decoder.decode("user-token")).thenReturn(userJwt("sid-1"));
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

    @Test
    void rejectsAnInvalidUserToken() {
        when(decoder.decode("bad-user")).thenThrow(new JwtException("invalid"));

        interceptor.interceptCall(call, headers("service-token", "bad-user"), next);

        assertClosedWith(Status.Code.UNAUTHENTICATED);
        verify(next, never()).startCall(any(), any());
    }

    @Test
    void rejectsAUserTokenOfARevokedSession() {
        when(revoked.isRevoked(eq("sid-1"), any(), any())).thenReturn(true);

        interceptor.interceptCall(call, headers("service-token", "user-token"), next);

        assertClosedWith(Status.Code.UNAUTHENTICATED);
        verify(next, never()).startCall(any(), any());
    }

    @Test
    void rejectsAUserTokenWhoseSubjectLostAllItsSessions() {
        when(decoder.decode("no-sid")).thenReturn(userJwt(null));
        when(revoked.isRevoked(any(), eq("member"), eq(ISSUED_AT))).thenReturn(true);

        interceptor.interceptCall(call, headers("service-token", "no-sid"), next);

        assertClosedWith(Status.Code.UNAUTHENTICATED);
        verify(next, never()).startCall(any(), any());
    }

    @Test
    void aUserTokenThatIsNotRevokedIsForwarded() {
        when(decoder.decode("no-sid")).thenReturn(userJwt(null));

        interceptor.interceptCall(call, headers("service-token", "no-sid"), next);

        verify(next).startCall(any(), any());
    }

    @Test
    void aServiceOnlyMethodNeedsNoUserToken() {
        String method =
                CoreSavingsQueryServiceGrpc.getListClosingBalancesMethod().getFullMethodName();
        ServerCall<ListClosingBalancesRequest, ListClosingBalancesResponse> jobCall = mock(ServerCall.class);
        ServerCallHandler<ListClosingBalancesRequest, ListClosingBalancesResponse> handler =
                mock(ServerCallHandler.class);
        when(jobCall.getMethodDescriptor()).thenReturn(CoreSavingsQueryServiceGrpc.getListClosingBalancesMethod());
        Metadata headers = new Metadata();
        headers.put(DualTokenServerInterceptor.AUTHORIZATION, "Bearer service-token");

        new DualTokenServerInterceptor(decoder, "savings.command", revoked, Set.of(method))
                .interceptCall(jobCall, headers, handler);

        verify(handler).startCall(jobCall, headers);
    }

    private static final Instant ISSUED_AT = Instant.parse("2026-12-11T10:00:00Z");

    private static Jwt userJwt(String sid) {
        Jwt.Builder builder = Jwt.withTokenValue("user-token")
                .header("alg", "ES256")
                .subject("member")
                .issuedAt(ISSUED_AT)
                .expiresAt(ISSUED_AT.plusSeconds(600));
        if (sid != null) {
            builder.claim("sid", sid);
        }
        return builder.build();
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

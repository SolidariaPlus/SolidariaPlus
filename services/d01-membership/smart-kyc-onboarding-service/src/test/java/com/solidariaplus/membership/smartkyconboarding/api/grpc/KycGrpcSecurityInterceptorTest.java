package com.solidariaplus.membership.smartkyconboarding.api.grpc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidariaplus.security.SolidariaJwtAuthenticationConverter;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.Status;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

class KycGrpcSecurityInterceptorTest {
    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
    private static final Metadata.Key<String> USER_TOKEN =
            Metadata.Key.of("x-user-token", Metadata.ASCII_STRING_MARSHALLER);
    private static final String VALID_SID = "0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90";

    @Test
    void acceptsBoardAndExternalConsultantOnlyWithBothValidTokens() {
        for (String role : List.of("BOARD", "EXTERNAL_CONSULTANT")) {
            M2mTokenDecoder m2mDecoder = mock(M2mTokenDecoder.class);
            JwtDecoder userDecoder = mock(JwtDecoder.class);
            when(m2mDecoder.decode("service-token")).thenReturn(serviceToken());
            when(userDecoder.decode("user-token")).thenReturn(userToken(role));
            KycGrpcSecurityInterceptor interceptor =
                    new KycGrpcSecurityInterceptor(m2mDecoder, userDecoder, new SolidariaJwtAuthenticationConverter());
            ServerCall<String, String> call = mock(ServerCall.class);
            ServerCallHandler<String, String> next = mock(ServerCallHandler.class);
            Metadata headers = headers(true, true);

            interceptor.interceptCall(call, headers, next);

            verify(next).startCall(same(call), same(headers));
            verify(call, never()).close(any(), any());
        }
    }

    @Test
    void rejectsMissingTokensAndNonReviewerUserRoles() {
        M2mTokenDecoder m2mDecoder = mock(M2mTokenDecoder.class);
        JwtDecoder userDecoder = mock(JwtDecoder.class);
        when(m2mDecoder.decode("service-token")).thenReturn(serviceToken());
        when(userDecoder.decode("user-token")).thenReturn(userToken("TELLER"));
        KycGrpcSecurityInterceptor interceptor =
                new KycGrpcSecurityInterceptor(m2mDecoder, userDecoder, new SolidariaJwtAuthenticationConverter());
        ServerCall<String, String> missingCall = mock(ServerCall.class);
        ServerCallHandler<String, String> next = mock(ServerCallHandler.class);

        interceptor.interceptCall(missingCall, headers(true, false), next);
        verify(missingCall).close(argThat(status -> status.getCode() == Status.Code.UNAUTHENTICATED), any());

        ServerCall<String, String> tellerCall = mock(ServerCall.class);
        interceptor.interceptCall(tellerCall, headers(true, true), next);
        verify(tellerCall).close(argThat(status -> status.getCode() == Status.Code.PERMISSION_DENIED), any());
        verify(next, never()).startCall(any(), any());
    }

    @Test
    void rejectsAUserTokenWithoutM2mServiceClaims() {
        M2mTokenDecoder m2mDecoder = mock(M2mTokenDecoder.class);
        JwtDecoder userDecoder = mock(JwtDecoder.class);
        when(m2mDecoder.decode("service-token")).thenReturn(userToken("BOARD"));
        KycGrpcSecurityInterceptor interceptor =
                new KycGrpcSecurityInterceptor(m2mDecoder, userDecoder, new SolidariaJwtAuthenticationConverter());
        ServerCall<String, String> call = mock(ServerCall.class);
        ServerCallHandler<String, String> next = mock(ServerCallHandler.class);

        interceptor.interceptCall(call, headers(true, true), next);

        verify(call).close(argThat(status -> status.getCode() == Status.Code.PERMISSION_DENIED), any());
        verify(userDecoder, never()).decode(any());
        verify(next, never()).startCall(any(), any());
    }

    private static Jwt serviceToken() {
        return Jwt.withTokenValue("service-token")
                .header("alg", "ES256")
                .subject("solidaria-services")
                .claim("roles", List.of("SERVICE"))
                .claim("amr", List.of("client_secret"))
                .claim("scope", List.of("solidaria.internal"))
                .issuedAt(Instant.parse("2026-11-25T15:00:00Z"))
                .expiresAt(Instant.parse("2026-11-25T15:30:00Z"))
                .build();
    }

    private static Jwt userToken(String role) {
        return Jwt.withTokenValue("user-token")
                .header("alg", "ES256")
                .subject("reviewer-sub")
                .claim("roles", List.of(role))
                .claim("fn", List.of())
                .claim("sid", VALID_SID)
                .issuedAt(Instant.parse("2026-11-25T15:00:00Z"))
                .expiresAt(Instant.parse("2026-11-25T15:30:00Z"))
                .build();
    }

    private static Metadata headers(boolean withServiceToken, boolean withUserToken) {
        Metadata headers = new Metadata();
        if (withServiceToken) {
            headers.put(AUTHORIZATION, "Bearer service-token");
        }
        if (withUserToken) {
            headers.put(USER_TOKEN, "Bearer user-token");
        }
        return headers;
    }
}

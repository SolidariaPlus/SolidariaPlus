package com.solidariaplus.membership.smartkyconboarding.api.grpc;

import io.grpc.Context;
import io.grpc.Contexts;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** Validates the same ES256 bearer tokens as the GraphQL resource server for gRPC calls. */
@Component
public final class KycGrpcSecurityInterceptor implements ServerInterceptor {
    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
    private static final Metadata.Key<String> USER_TOKEN =
            Metadata.Key.of("x-user-token", Metadata.ASCII_STRING_MARSHALLER);
    private final M2mTokenDecoder m2mDecoder;
    private final JwtDecoder userTokenDecoder;
    private final Converter<Jwt, AbstractAuthenticationToken> converter;

    public KycGrpcSecurityInterceptor(
            M2mTokenDecoder m2mDecoder,
            @Qualifier("solidariaJwtDecoder") JwtDecoder userTokenDecoder,
            com.solidariaplus.security.SolidariaJwtAuthenticationConverter converter) {
        this.m2mDecoder = Objects.requireNonNull(m2mDecoder);
        this.userTokenDecoder = Objects.requireNonNull(userTokenDecoder);
        this.converter = Objects.requireNonNull(converter);
    }

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call, Metadata headers, ServerCallHandler<ReqT, RespT> next) {
        String m2mToken = bearer(headers.get(AUTHORIZATION));
        String userToken = token(headers.get(USER_TOKEN));
        if (m2mToken == null || userToken == null) {
            reject(call, Status.UNAUTHENTICATED, "Both service and user authentication are required.");
            return new ServerCall.Listener<>() {};
        }
        try {
            Jwt serviceJwt = m2mDecoder.decode(m2mToken);
            if (!isServiceToken(serviceJwt)) {
                reject(call, Status.PERMISSION_DENIED, "Service authentication is not authorized.");
                return new ServerCall.Listener<>() {};
            }
            Jwt userJwt = userTokenDecoder.decode(userToken);
            JwtAuthenticationToken authentication = (JwtAuthenticationToken) converter.convert(userJwt);
            if (!hasReviewerRole(authentication)) {
                reject(call, Status.PERMISSION_DENIED, "User authentication is not authorized.");
                return new ServerCall.Listener<>() {};
            }
            Context context = Context.current().withValue(GrpcSecurityContext.AUTHENTICATION, authentication);
            return Contexts.interceptCall(context, call, headers, next);
        } catch (RuntimeException invalidToken) {
            reject(call, Status.UNAUTHENTICATED, "Authentication is required.");
            return new ServerCall.Listener<>() {};
        }
    }

    private static boolean isServiceToken(Jwt jwt) {
        return contains(jwt.getClaim("roles"), "SERVICE")
                && contains(jwt.getClaim("amr"), "client_secret")
                && contains(jwt.getClaim("scope"), "solidaria.internal");
    }

    private static boolean hasReviewerRole(JwtAuthenticationToken authentication) {
        return authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .anyMatch(role -> role.equals("ROLE_BOARD") || role.equals("ROLE_EXTERNAL_CONSULTANT"));
    }

    private static boolean contains(Object claim, String expected) {
        if (claim instanceof Collection<?> values) {
            return values.contains(expected);
        }
        return claim instanceof String value && List.of(value.split("\\s+")).contains(expected);
    }

    private static String bearer(String header) {
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        String value = header.substring(7).trim();
        return value.isEmpty() ? null : value;
    }

    private static String token(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        String value = header.trim();
        String bearer = bearer(value);
        return bearer == null ? value : bearer;
    }

    private static <ReqT, RespT> void reject(ServerCall<ReqT, RespT> call, Status status, String description) {
        call.close(status.withDescription(description), new Metadata());
    }
}

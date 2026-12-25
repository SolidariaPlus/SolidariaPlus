package com.solidaria.savings.adapter.in.grpc;

import com.solidaria.savings.application.port.output.RevokedSessionPort;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import java.util.Arrays;
import java.util.Collection;
import java.util.Set;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

/**
 * Requires the service token (M2M, with the scope of the service) and the token of the user on whose behalf it calls.
 * Both must be valid, and the session of the user token must not have been revoked (ADR-083). The methods called by
 * scheduled jobs, which act for no user, need the service token only.
 */
public final class DualTokenServerInterceptor implements ServerInterceptor {
    static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("Authorization", Metadata.ASCII_STRING_MARSHALLER);
    static final Metadata.Key<String> USER_TOKEN = Metadata.Key.of("X-User-Token", Metadata.ASCII_STRING_MARSHALLER);

    private final JwtDecoder jwtDecoder;
    private final String requiredScope;
    private final RevokedSessionPort revokedSessions;
    private final Set<String> serviceOnlyMethods;

    public DualTokenServerInterceptor(JwtDecoder jwtDecoder, String requiredScope, RevokedSessionPort revokedSessions) {
        this(jwtDecoder, requiredScope, revokedSessions, Set.of());
    }

    public DualTokenServerInterceptor(
            JwtDecoder jwtDecoder,
            String requiredScope,
            RevokedSessionPort revokedSessions,
            Set<String> serviceOnlyMethods) {
        this.serviceOnlyMethods = serviceOnlyMethods;
        this.jwtDecoder = jwtDecoder;
        this.requiredScope = requiredScope;
        this.revokedSessions = revokedSessions;
    }

    @Override
    public <RequestT, ResponseT> ServerCall.Listener<RequestT> interceptCall(
            ServerCall<RequestT, ResponseT> call, Metadata headers, ServerCallHandler<RequestT, ResponseT> next) {
        if (jwtDecoder == null) {
            call.close(Status.UNAUTHENTICATED.withDescription("JWT decoder not configured"), new Metadata());
            return new ServerCall.Listener<>() {};
        }

        String authorization = headers.get(AUTHORIZATION);
        String userToken = headers.get(USER_TOKEN);
        boolean needsUser = call.getMethodDescriptor() == null
                || !serviceOnlyMethods.contains(call.getMethodDescriptor().getFullMethodName());
        if (authorization == null
                || !authorization.startsWith("Bearer ")
                || needsUser && (userToken == null || userToken.isBlank())) {
            call.close(
                    Status.UNAUTHENTICATED.withDescription("Both service and user tokens are required"),
                    new Metadata());
            return new ServerCall.Listener<>() {};
        }

        Jwt serviceJwt;
        try {
            serviceJwt = jwtDecoder.decode(authorization.substring("Bearer ".length()));
        } catch (JwtException exception) {
            call.close(Status.UNAUTHENTICATED.withDescription("Token validation failed"), new Metadata());
            return new ServerCall.Listener<>() {};
        }

        if (!hasRequiredScope(serviceJwt)) {
            call.close(Status.PERMISSION_DENIED.withDescription("Required service scope is missing"), new Metadata());
            return new ServerCall.Listener<>() {};
        }

        if (!needsUser) {
            return next.startCall(call, headers);
        }

        Jwt userJwt;
        try {
            userJwt = jwtDecoder.decode(userToken);
        } catch (JwtException exception) {
            call.close(Status.UNAUTHENTICATED.withDescription("User token validation failed"), new Metadata());
            return new ServerCall.Listener<>() {};
        }

        if (userJwt != null
                && revokedSessions != null
                && revokedSessions.isRevoked(
                        userJwt.getClaimAsString("sid"), userJwt.getSubject(), userJwt.getIssuedAt())) {
            call.close(Status.UNAUTHENTICATED.withDescription("Session revoked"), new Metadata());
            return new ServerCall.Listener<>() {};
        }

        return next.startCall(call, headers);
    }

    private boolean hasRequiredScope(Jwt token) {
        Object scopeClaim = token.getClaims().get("scope");
        if (scopeClaim instanceof String scopes) {
            return Arrays.asList(scopes.split("\\s+")).contains(requiredScope);
        }
        if (scopeClaim instanceof Collection<?> scopes) {
            return scopes.contains(requiredScope);
        }
        return false;
    }
}

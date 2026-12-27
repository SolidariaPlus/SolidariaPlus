package com.solidariaplus.tellertreasury.tellertransactions.adapter.output.grpc;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.M2mTokenProvider;
import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.OutboundAdapter;
import io.grpc.Metadata;
import io.grpc.stub.AbstractStub;
import io.grpc.stub.MetadataUtils;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Every call carries the service token and, when a request is being served, the token of its user (ADR-022).
 * Background work has no user, so the callee decides whether to accept it.
 */
@Component
@OutboundAdapter
public class CallCredentialsHeaders {

    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("Authorization", Metadata.ASCII_STRING_MARSHALLER);
    private static final Metadata.Key<String> USER_TOKEN =
            Metadata.Key.of("X-User-Token", Metadata.ASCII_STRING_MARSHALLER);

    private final M2mTokenProvider serviceToken;

    public CallCredentialsHeaders(M2mTokenProvider serviceToken) {
        this.serviceToken = serviceToken;
    }

    <S extends AbstractStub<S>> S prepare(S stub, Duration deadline) {
        Metadata headers = new Metadata();
        headers.put(AUTHORIZATION, "Bearer " + serviceToken.token());
        currentUser().ifPresent(user -> headers.put(USER_TOKEN, user.getTokenValue()));
        return stub.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
                .withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS);
    }

    static Optional<Jwt> currentUser() {
        return SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken user
                ? Optional.of(user.getToken())
                : Optional.empty();
    }
}

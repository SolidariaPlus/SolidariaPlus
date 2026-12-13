package com.solidariaplus.membership.smartkyconboarding.api.grpc;

import io.grpc.Context;
import org.springframework.security.core.Authentication;

final class GrpcSecurityContext {
    static final Context.Key<Authentication> AUTHENTICATION = Context.key("solidaria-authentication");

    private GrpcSecurityContext() {}
}

package com.solidariaplus.membership.smartkyconboarding.api.graphql;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import java.util.Map;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;

@Component
public final class KycGraphQlExceptionResolver extends DataFetcherExceptionResolverAdapter {
    @Override
    protected GraphQLError resolveToSingleError(Throwable exception, DataFetchingEnvironment environment) {
        String code = "DEPENDENCY_UNAVAILABLE";
        String message = "The request could not be completed.";
        if (exception instanceof DomainException domainException) {
            code = domainException.errorCode().code();
            message = "The request could not be completed.";
        } else if (exception instanceof AccessDeniedException) {
            code = "FORBIDDEN";
            message = "The caller is not authorized.";
        } else if (exception instanceof AuthenticationException) {
            code = "UNAUTHENTICATED";
            message = "Authentication is required.";
        } else if (exception instanceof IllegalArgumentException) {
            code = "VALIDATION_FAILED";
            message = "The request is invalid.";
        }
        GraphqlErrorBuilder<?> errorBuilder =
                environment == null ? GraphqlErrorBuilder.newError() : GraphqlErrorBuilder.newError(environment);
        return errorBuilder.message(message).extensions(Map.of("code", code)).build();
    }
}

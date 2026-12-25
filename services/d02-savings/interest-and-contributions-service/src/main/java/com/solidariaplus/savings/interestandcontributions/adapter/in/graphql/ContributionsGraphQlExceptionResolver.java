package com.solidariaplus.savings.interestandcontributions.adapter.in.graphql;

import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import java.time.DateTimeException;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/** Errors carry a {@code ContributionsErrorCode}; an unexpected failure never sends its message to the client. */
@Component
public class ContributionsGraphQlExceptionResolver extends DataFetcherExceptionResolverAdapter {

    private static final Logger LOG = LoggerFactory.getLogger(ContributionsGraphQlExceptionResolver.class);

    @Override
    protected GraphQLError resolveToSingleError(Throwable exception, DataFetchingEnvironment environment) {
        String correlationId = UUID.randomUUID().toString();
        if (exception instanceof DomainException rule) {
            // RATE_NOT_CONFIGURED only happens in the jobs and is not part of the GraphQL contract
            String code = rule.code() == DomainException.Code.RATE_NOT_CONFIGURED
                    ? "VALIDATION_FAILED"
                    : rule.code().name();
            ErrorType type =
                    rule.code() == DomainException.Code.MEMBER_NOT_FOUND ? ErrorType.NOT_FOUND : ErrorType.BAD_REQUEST;
            return error(environment, type, code, rule.getMessage(), correlationId);
        }
        if (exception instanceof AccessDeniedException) {
            return error(environment, ErrorType.FORBIDDEN, "FORBIDDEN", "Access denied", correlationId);
        }
        if (exception instanceof DateTimeException || exception instanceof IllegalArgumentException) {
            return error(environment, ErrorType.BAD_REQUEST, "VALIDATION_FAILED", "Invalid value", correlationId);
        }
        LOG.error("GraphQL field {} failed ({})", environment.getField().getName(), correlationId, exception);
        return error(environment, ErrorType.INTERNAL_ERROR, "DEPENDENCY_UNAVAILABLE", "Internal error", correlationId);
    }

    private static GraphQLError error(
            DataFetchingEnvironment environment, ErrorType type, String code, String message, String correlationId) {
        return GraphqlErrorBuilder.newError(environment)
                .errorType(type)
                .message(message)
                .extensions(Map.of("code", code, "correlationId", correlationId))
                .build();
    }
}

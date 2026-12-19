package com.solidaria.savings.adapter.in.graphql;

import com.solidaria.savings.application.exception.SavingsApplicationException;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Turns failures into GraphQL errors whose {@code extensions.code} is a {@code SavingsErrorCode} of the contract. The
 * message of an unexpected failure is never sent to the client; the correlation id lets support find it in the logs.
 */
@Component
public class SavingsGraphQlExceptionResolver extends DataFetcherExceptionResolverAdapter {

    private static final Logger LOG = LoggerFactory.getLogger(SavingsGraphQlExceptionResolver.class);

    @Override
    protected GraphQLError resolveToSingleError(Throwable exception, DataFetchingEnvironment environment) {
        String correlationId = UUID.randomUUID().toString();
        if (exception instanceof SavingsApplicationException business) {
            return error(
                    environment, errorType(business), business.kind().name(), business.getMessage(), correlationId);
        }
        if (exception instanceof AccessDeniedException) {
            return error(environment, ErrorType.FORBIDDEN, "FORBIDDEN", "Access denied", correlationId);
        }
        LOG.error(
                "Unexpected failure in GraphQL field {} (correlationId={})",
                environment.getField().getName(),
                correlationId,
                exception);
        return error(environment, ErrorType.INTERNAL_ERROR, "DEPENDENCY_UNAVAILABLE", "Internal error", correlationId);
    }

    private static ErrorType errorType(SavingsApplicationException exception) {
        return switch (exception.kind()) {
            case ACCOUNT_NOT_FOUND, HOLD_NOT_FOUND -> ErrorType.NOT_FOUND;
            case MEMBER_NOT_ELIGIBLE -> ErrorType.FORBIDDEN;
            default -> ErrorType.BAD_REQUEST;
        };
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

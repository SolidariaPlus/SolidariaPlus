package com.solidariaplus.tellertreasury.tellertransactions.adapter.in.graphql;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/** Errors carry a {@code TellerErrorCode}; an unexpected failure never sends its message to the client. */
@Component
public class TellerGraphQlExceptionResolver extends DataFetcherExceptionResolverAdapter {

    private static final Logger LOG = LoggerFactory.getLogger(TellerGraphQlExceptionResolver.class);

    @Override
    protected GraphQLError resolveToSingleError(Throwable exception, DataFetchingEnvironment environment) {
        String correlationId = UUID.randomUUID().toString();
        Map<String, Object> extensions = new HashMap<>(Map.of("correlationId", correlationId));
        if (exception instanceof DomainException rule) {
            return error(environment, typeOf(rule.code()), rule.code(), rule.getMessage(), extensions);
        }
        if (exception instanceof UnresolvedOperationException unresolved) {
            extensions.put("transactionId", unresolved.transactionId().toString());
            return error(
                    environment,
                    ErrorType.INTERNAL_ERROR,
                    DomainException.Code.TELLER_OPERATION_UNRESOLVED,
                    unresolved.getMessage(),
                    extensions);
        }
        if (exception instanceof AccessDeniedException) {
            return error(environment, ErrorType.FORBIDDEN, DomainException.Code.FORBIDDEN, "Access denied", extensions);
        }
        if (exception instanceof IllegalArgumentException) {
            return error(
                    environment,
                    ErrorType.BAD_REQUEST,
                    DomainException.Code.VALIDATION_FAILED,
                    "Invalid value",
                    extensions);
        }
        LOG.error("GraphQL field {} failed ({})", environment.getField().getName(), correlationId, exception);
        return error(
                environment,
                ErrorType.INTERNAL_ERROR,
                DomainException.Code.DEPENDENCY_UNAVAILABLE,
                "Internal error",
                extensions);
    }

    private static ErrorType typeOf(DomainException.Code code) {
        return switch (code) {
            case NOT_FOUND -> ErrorType.NOT_FOUND;
            case FORBIDDEN, SAME_PERSON_NOT_ALLOWED -> ErrorType.FORBIDDEN;
            case DEPENDENCY_UNAVAILABLE, TELLER_OPERATION_UNRESOLVED -> ErrorType.INTERNAL_ERROR;
            default -> ErrorType.BAD_REQUEST;
        };
    }

    private static GraphQLError error(
            DataFetchingEnvironment environment,
            ErrorType type,
            DomainException.Code code,
            String message,
            Map<String, Object> extensions) {
        extensions.put("code", code.name());
        return GraphqlErrorBuilder.newError(environment)
                .errorType(type)
                .message(message)
                .extensions(extensions)
                .build();
    }
}

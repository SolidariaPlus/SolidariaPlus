package com.solidariaplus.tellertreasury.vaultreconciliation.web;

import com.solidariaplus.tellertreasury.vaultreconciliation.model.BusinessRuleException;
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

/** Errors carry a code; an unexpected failure never sends its message to the client. */
@Component
public class GraphQlExceptionResolver extends DataFetcherExceptionResolverAdapter {

    private static final Logger LOG = LoggerFactory.getLogger(GraphQlExceptionResolver.class);

    @Override
    protected GraphQLError resolveToSingleError(Throwable exception, DataFetchingEnvironment environment) {
        if (exception instanceof BusinessRuleException rule) {
            ErrorType type =
                    rule.code() == BusinessRuleException.Code.NOT_FOUND ? ErrorType.NOT_FOUND : ErrorType.BAD_REQUEST;
            return error(environment, type, rule.code().name(), rule.getMessage());
        }
        if (exception instanceof AccessDeniedException) {
            return error(environment, ErrorType.FORBIDDEN, "FORBIDDEN", "Access denied");
        }
        String correlationId = UUID.randomUUID().toString();
        LOG.error("GraphQL field {} failed ({})", environment.getField().getName(), correlationId, exception);
        return error(environment, ErrorType.INTERNAL_ERROR, "INTERNAL_ERROR", "Internal error " + correlationId);
    }

    private static GraphQLError error(
            DataFetchingEnvironment environment, ErrorType type, String code, String message) {
        return GraphqlErrorBuilder.newError(environment)
                .errorType(type)
                .message(message)
                .extensions(Map.of("code", code))
                .build();
    }
}

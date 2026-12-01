package com.solidariaplus.membership.membermanagement.api.graphql;

import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import jakarta.validation.ConstraintViolationException;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindException;

/**
 * Maps failures to {@code extensions.code}. Messages are fixed texts or field names, never values, so
 * no personal data reaches the response. Anything unmapped is reported by Spring as INTERNAL_ERROR.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GraphQlExceptionResolver extends DataFetcherExceptionResolverAdapter {

    @Override
    protected GraphQLError resolveToSingleError(Throwable failure, DataFetchingEnvironment environment) {
        return switch (failure) {
            case DomainException domain -> error(environment, domain.code());
            case AccessDeniedException denied ->
                error(environment, ErrorType.FORBIDDEN, "FORBIDDEN", "Access is denied");
            case ConstraintViolationException invalid ->
                invalid(
                        environment,
                        invalid.getConstraintViolations().stream()
                                .map(violation -> violation.getPropertyPath().toString())
                                .sorted()
                                .collect(Collectors.joining(", ")));
            case BindException binding ->
                invalid(
                        environment,
                        binding.getFieldErrors().stream()
                                .map(field -> field.getField())
                                .sorted()
                                .collect(Collectors.joining(", ")));
            case ConcurrencyFailureException concurrent -> error(environment, ErrorCode.CONCURRENT_MODIFICATION);
            case DataIntegrityViolationException integrity -> integrity(environment, integrity);
            default -> null;
        };
    }

    private static GraphQLError integrity(DataFetchingEnvironment environment, DataIntegrityViolationException e) {
        String cause = String.valueOf(e.getMostSpecificCause().getMessage());
        if (cause.contains("identity_number_bidx")) {
            return error(environment, ErrorCode.IDENTITY_NUMBER_ALREADY_REGISTERED);
        }
        return cause.contains("certificate_number") ? invalid(environment, "input.certificateNumber") : null;
    }

    private static GraphQLError invalid(DataFetchingEnvironment environment, String fields) {
        return error(
                environment, ErrorType.BAD_REQUEST, ErrorCode.VALIDATION_FAILED.name(), "Invalid fields: " + fields);
    }

    private static GraphQLError error(DataFetchingEnvironment environment, ErrorCode code) {
        ErrorType type = code == ErrorCode.MEMBER_NOT_FOUND ? ErrorType.NOT_FOUND : ErrorType.BAD_REQUEST;
        return error(environment, type, code.name(), code.message());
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

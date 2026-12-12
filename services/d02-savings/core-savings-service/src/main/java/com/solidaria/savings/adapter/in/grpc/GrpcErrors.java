package com.solidaria.savings.adapter.in.grpc;

import com.google.protobuf.Any;
import com.google.protobuf.Timestamp;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.contract.v1.ErrorCode;
import com.solidaria.savings.contract.v1.ErrorDetail;
import com.solidaria.savings.contract.v1.Money;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.protobuf.StatusProto;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.TransientDataAccessException;

/**
 * Translates failures into gRPC statuses. The {@code ErrorDetail} of the contract travels in the details of the
 * status, so a client reads the stable {@link ErrorCode} instead of parsing a message. The message of an unexpected
 * failure stays in the logs; the correlation id ties both together.
 */
final class GrpcErrors {

    private static final Logger LOG = LoggerFactory.getLogger(GrpcErrors.class);

    private GrpcErrors() {}

    static StatusRuntimeException toStatus(Throwable failure) {
        String correlationId = UUID.randomUUID().toString();
        if (failure instanceof StatusRuntimeException already) {
            return already;
        }
        if (failure instanceof SavingsApplicationException business) {
            return build(codeOf(business), errorCodeOf(business), business.getMessage(), correlationId);
        }
        if (failure instanceof DuplicateKeyException || failure instanceof ConcurrencyFailureException) {
            LOG.warn("Concurrent modification (correlationId={}): {}", correlationId, failure.getMessage());
            return build(
                    Status.Code.ABORTED,
                    ErrorCode.ERROR_CODE_CONCURRENT_MODIFICATION,
                    "The account was modified concurrently; retry with the same idempotency key",
                    correlationId);
        }
        if (failure instanceof TransientDataAccessException) {
            LOG.error("Dependency unavailable (correlationId={})", correlationId, failure);
            return build(
                    Status.Code.UNAVAILABLE,
                    ErrorCode.ERROR_CODE_DEPENDENCY_UNAVAILABLE,
                    "A dependency is unavailable",
                    correlationId);
        }
        LOG.error("Unexpected failure (correlationId={})", correlationId, failure);
        return build(Status.Code.INTERNAL, ErrorCode.ERROR_CODE_UNSPECIFIED, "Internal error", correlationId);
    }

    /** A movement the prudential limits (N-03, N-04) stopped: the request is valid, the state forbids it. */
    static StatusRuntimeException limitBreach(String message) {
        return build(
                Status.Code.FAILED_PRECONDITION,
                ErrorCode.ERROR_CODE_VALIDATION_FAILED,
                message,
                UUID.randomUUID().toString());
    }

    static StatusRuntimeException notFound(String message) {
        return build(
                Status.Code.NOT_FOUND,
                ErrorCode.ERROR_CODE_NOT_FOUND,
                message,
                UUID.randomUUID().toString());
    }

    private static Status.Code codeOf(SavingsApplicationException exception) {
        return switch (exception.kind()) {
            case ACCOUNT_NOT_FOUND, HOLD_NOT_FOUND -> Status.Code.NOT_FOUND;
            case ACCOUNT_CLOSED, INSUFFICIENT_FUNDS -> Status.Code.FAILED_PRECONDITION;
            case MEMBER_NOT_ELIGIBLE -> Status.Code.PERMISSION_DENIED;
            case VALIDATION_FAILED -> Status.Code.INVALID_ARGUMENT;
            case IDEMPOTENCY_KEY_REUSED -> Status.Code.ALREADY_EXISTS;
        };
    }

    private static ErrorCode errorCodeOf(SavingsApplicationException exception) {
        return switch (exception.kind()) {
            case ACCOUNT_NOT_FOUND -> ErrorCode.ERROR_CODE_ACCOUNT_NOT_FOUND;
            case ACCOUNT_CLOSED -> ErrorCode.ERROR_CODE_ACCOUNT_CLOSED;
            case INSUFFICIENT_FUNDS -> ErrorCode.ERROR_CODE_INSUFFICIENT_FUNDS;
            case HOLD_NOT_FOUND -> ErrorCode.ERROR_CODE_HOLD_NOT_FOUND;
            case MEMBER_NOT_ELIGIBLE -> ErrorCode.ERROR_CODE_FORBIDDEN;
            case VALIDATION_FAILED -> ErrorCode.ERROR_CODE_VALIDATION_FAILED;
            case IDEMPOTENCY_KEY_REUSED -> ErrorCode.ERROR_CODE_IDEMPOTENCY_KEY_REUSED;
        };
    }

    private static StatusRuntimeException build(
            Status.Code code, ErrorCode errorCode, String message, String correlationId) {
        ErrorDetail detail = ErrorDetail.newBuilder()
                .setCode(errorCode)
                .setMessage(message)
                .setCorrelationId(correlationId)
                .build();
        com.google.rpc.Status status = com.google.rpc.Status.newBuilder()
                .setCode(code.value())
                .setMessage(message)
                .addDetails(Any.pack(detail))
                .build();
        return StatusProto.toStatusRuntimeException(status);
    }

    static Money money(long minorUnits, String currencyCode) {
        return Money.newBuilder()
                .setCurrencyCode(currencyCode)
                .setMinorUnits(minorUnits)
                .build();
    }

    static Timestamp timestamp(Instant instant) {
        return Timestamp.newBuilder()
                .setSeconds(instant.getEpochSecond())
                .setNanos(instant.getNano())
                .build();
    }

    static Instant instant(Timestamp timestamp) {
        return Instant.ofEpochSecond(timestamp.getSeconds(), timestamp.getNanos());
    }
}

package com.solidaria.savings.adapter.in.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.exception.SavingsApplicationException.Kind;
import com.solidaria.savings.contract.v1.ErrorCode;
import com.solidaria.savings.contract.v1.ErrorDetail;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.protobuf.StatusProto;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

class GrpcErrorsTest {

    private static ErrorDetail detail(StatusRuntimeException exception) throws Exception {
        return StatusProto.fromThrowable(exception).getDetails(0).unpack(ErrorDetail.class);
    }

    @Test
    void mapsEveryBusinessFailureToItsStatusAndStableErrorCode() throws Exception {
        record Expected(Kind kind, Status.Code status, ErrorCode code) {}
        var cases = java.util.List.of(
                new Expected(Kind.ACCOUNT_NOT_FOUND, Status.Code.NOT_FOUND, ErrorCode.ERROR_CODE_ACCOUNT_NOT_FOUND),
                new Expected(Kind.HOLD_NOT_FOUND, Status.Code.NOT_FOUND, ErrorCode.ERROR_CODE_HOLD_NOT_FOUND),
                new Expected(Kind.ACCOUNT_CLOSED, Status.Code.FAILED_PRECONDITION, ErrorCode.ERROR_CODE_ACCOUNT_CLOSED),
                new Expected(
                        Kind.INSUFFICIENT_FUNDS,
                        Status.Code.FAILED_PRECONDITION,
                        ErrorCode.ERROR_CODE_INSUFFICIENT_FUNDS),
                new Expected(Kind.MEMBER_NOT_ELIGIBLE, Status.Code.PERMISSION_DENIED, ErrorCode.ERROR_CODE_FORBIDDEN),
                new Expected(
                        Kind.VALIDATION_FAILED, Status.Code.INVALID_ARGUMENT, ErrorCode.ERROR_CODE_VALIDATION_FAILED),
                new Expected(
                        Kind.IDEMPOTENCY_KEY_REUSED,
                        Status.Code.ALREADY_EXISTS,
                        ErrorCode.ERROR_CODE_IDEMPOTENCY_KEY_REUSED));

        for (Expected expected : cases) {
            StatusRuntimeException status =
                    GrpcErrors.toStatus(new SavingsApplicationException(expected.kind(), "boom"));

            assertThat(status.getStatus().getCode()).as(expected.kind().name()).isEqualTo(expected.status());
            assertThat(detail(status).getCode()).isEqualTo(expected.code());
            assertThat(detail(status).getCorrelationId()).isNotBlank();
        }
    }

    @Test
    void aConcurrentDuplicateIsAbortedSoTheClientRetriesWithTheSameKey() throws Exception {
        StatusRuntimeException status = GrpcErrors.toStatus(new DuplicateKeyException("pk"));

        assertThat(status.getStatus().getCode()).isEqualTo(Status.Code.ABORTED);
        assertThat(detail(status).getCode()).isEqualTo(ErrorCode.ERROR_CODE_CONCURRENT_MODIFICATION);
    }

    @Test
    void anUnexpectedFailureNeverLeaksItsMessage() throws Exception {
        StatusRuntimeException status = GrpcErrors.toStatus(new IllegalStateException("password=secret"));

        assertThat(status.getStatus().getCode()).isEqualTo(Status.Code.INTERNAL);
        assertThat(status.getMessage()).doesNotContain("secret");
        assertThat(detail(status).getMessage()).doesNotContain("secret");
    }

    @Test
    void aLimitBreachIsAFailedPrecondition() {
        assertThat(GrpcErrors.limitBreach("N-03").getStatus().getCode()).isEqualTo(Status.Code.FAILED_PRECONDITION);
    }
}

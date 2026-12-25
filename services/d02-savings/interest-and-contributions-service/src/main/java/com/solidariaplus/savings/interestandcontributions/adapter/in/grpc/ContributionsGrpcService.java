package com.solidariaplus.savings.interestandcontributions.adapter.in.grpc;

import com.google.protobuf.Any;
import com.google.protobuf.Timestamp;
import com.solidariaplus.savings.interestandcontributions.adapter.config.InboundAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.in.GetMemberDuesUseCase;
import com.solidariaplus.savings.interestandcontributions.contract.v1.ContributionsErrorCode;
import com.solidariaplus.savings.interestandcontributions.contract.v1.ContributionsErrorDetail;
import com.solidariaplus.savings.interestandcontributions.contract.v1.ContributionsServiceGrpc;
import com.solidariaplus.savings.interestandcontributions.contract.v1.DueType;
import com.solidariaplus.savings.interestandcontributions.contract.v1.GetOutstandingDuesRequest;
import com.solidariaplus.savings.interestandcontributions.contract.v1.OutstandingDue;
import com.solidariaplus.savings.interestandcontributions.contract.v1.OutstandingDues;
import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.protobuf.StatusProto;
import io.grpc.stub.StreamObserver;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Outstanding dues for the teller window of MS-08 (RF-04-11). */
@Service
@InboundAdapter
public class ContributionsGrpcService extends ContributionsServiceGrpc.ContributionsServiceImplBase {

    private static final Logger LOG = LoggerFactory.getLogger(ContributionsGrpcService.class);

    private final GetMemberDuesUseCase memberDues;
    private final Clock clock;

    public ContributionsGrpcService(GetMemberDuesUseCase memberDues, Clock clock) {
        this.memberDues = memberDues;
        this.clock = clock;
    }

    @Override
    public void getOutstandingDues(GetOutstandingDuesRequest request, StreamObserver<OutstandingDues> observer) {
        try {
            UUID memberId = UUID.fromString(request.getMemberId());
            GetMemberDuesUseCase.MemberDues dues = memberDues.get(memberId);
            Instant now = clock.instant();
            observer.onNext(OutstandingDues.newBuilder()
                    .setMemberId(memberId.toString())
                    .addAllDues(dues.dues().stream()
                            .map(ContributionsGrpcService::message)
                            .toList())
                    .setTotalOutstandingCents(dues.totalOutstanding().cents())
                    .setAsOf(Timestamp.newBuilder()
                            .setSeconds(now.getEpochSecond())
                            .setNanos(now.getNano()))
                    .build());
            observer.onCompleted();
        } catch (IllegalArgumentException e) {
            observer.onError(error(
                    Status.Code.INVALID_ARGUMENT,
                    ContributionsErrorCode.CONTRIBUTIONS_ERROR_CODE_VALIDATION_FAILED,
                    "member_id must be a UUID"));
        } catch (DomainException e) {
            boolean notFound = e.code() == DomainException.Code.MEMBER_NOT_FOUND;
            observer.onError(error(
                    notFound ? Status.Code.NOT_FOUND : Status.Code.INVALID_ARGUMENT,
                    notFound
                            ? ContributionsErrorCode.CONTRIBUTIONS_ERROR_CODE_MEMBER_NOT_FOUND
                            : ContributionsErrorCode.CONTRIBUTIONS_ERROR_CODE_VALIDATION_FAILED,
                    e.getMessage()));
        } catch (RuntimeException e) {
            LOG.error("GetOutstandingDues failed", e);
            observer.onError(error(
                    Status.Code.UNAVAILABLE,
                    ContributionsErrorCode.CONTRIBUTIONS_ERROR_CODE_DEPENDENCY_UNAVAILABLE,
                    "A dependency is unavailable"));
        }
    }

    private static OutstandingDue message(Due due) {
        return OutstandingDue.newBuilder()
                .setDueId(due.dueId().toString())
                .setDueType(
                        due.type() == com.solidariaplus.savings.interestandcontributions.domain.dues.DueType.ORDINARY
                                ? DueType.DUE_TYPE_ORDINARY
                                : DueType.DUE_TYPE_EXTRAORDINARY)
                .setPeriod(due.period())
                .setDueDate(due.dueDate().toString())
                .setAmountCents(due.amount().cents())
                .setOutstandingCents(due.outstanding().cents())
                .build();
    }

    private static StatusRuntimeException error(Status.Code code, ContributionsErrorCode errorCode, String message) {
        ContributionsErrorDetail detail = ContributionsErrorDetail.newBuilder()
                .setCode(errorCode)
                .setMessage(message)
                .setCorrelationId(UUID.randomUUID().toString())
                .build();
        return StatusProto.toStatusRuntimeException(com.google.rpc.Status.newBuilder()
                .setCode(code.value())
                .setMessage(message)
                .addDetails(Any.pack(detail))
                .build());
    }
}

package com.solidariaplus.membership.smartkyconboarding.api.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.google.rpc.ErrorInfo;
import com.google.rpc.Status;
import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.GetKycFileUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ListSupervisionKycFilesUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.RequestDocumentDownloadUseCase;
import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import io.grpc.Context;
import io.grpc.StatusRuntimeException;
import io.grpc.protobuf.StatusProto;
import io.grpc.stub.StreamObserver;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;

class KycReviewGrpcServiceTest {
    private static final UUID FILE_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90");

    @Test
    void mapsKycFileDtoAndAuthenticatedReviewerToProtoResponse() {
        var now = java.time.Instant.parse("2026-11-25T15:04:05Z");
        KycFileDto dto = new KycFileDto(
                FILE_ID,
                UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a91"),
                "OPEN",
                "AI_ASSISTED",
                "reviewer",
                now,
                now,
                3,
                java.util.List.of(),
                null,
                null);
        GetKycFileUseCase getKycFile = (fileId, actorSub, actorRole) -> dto;
        KycReviewGrpcService service = new KycReviewGrpcService(
                mock(ListSupervisionKycFilesUseCase.class), getKycFile, mock(RequestDocumentDownloadUseCase.class));
        Context context = Context.current()
                .withValue(
                        GrpcSecurityContext.AUTHENTICATION,
                        new TestingAuthenticationToken("reviewer", null, "ROLE_BOARD"));
        Context previous = context.attach();
        try {
            RecordingObserver<KycFile> observer = new RecordingObserver<>();
            service.getKycFile(
                    GetKycFileRequest.newBuilder()
                            .setKycFileId(FILE_ID.toString())
                            .setSupervision("opaque-grant")
                            .build(),
                    observer);

            assertThat(observer.value.getKycFileId()).isEqualTo(FILE_ID.toString());
            assertThat(observer.value.getStatus()).isEqualTo("OPEN");
            assertThat(observer.error).isNull();
        } finally {
            context.detach(previous);
        }
    }

    @Test
    void passesSupervisionGrantAndReturnsRichPermissionDeniedStatus() throws Exception {
        String[] suppliedGrant = new String[1];
        GetKycFileUseCase getKycFile = new GetKycFileUseCase() {
            @Override
            public com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto get(
                    UUID fileId, String actorSub, String actorRole) {
                throw new AssertionError("supervision overload must be used");
            }

            @Test
            void deniesUnapprovedRoleAndMissingSupervisionGrantBeforeCallingUseCases() throws Exception {
                GetKycFileUseCase getKycFile = mock(GetKycFileUseCase.class);
                KycReviewGrpcService service = new KycReviewGrpcService(
                        mock(ListSupervisionKycFilesUseCase.class),
                        getKycFile,
                        mock(RequestDocumentDownloadUseCase.class));
                Context context = Context.current()
                        .withValue(
                                GrpcSecurityContext.AUTHENTICATION,
                                new TestingAuthenticationToken("teller", null, "ROLE_TELLER"));
                Context previous = context.attach();
                try {
                    RecordingObserver<KycFile> observer = new RecordingObserver<>();
                    service.getKycFile(
                            GetKycFileRequest.newBuilder()
                                    .setKycFileId(FILE_ID.toString())
                                    .setSupervision("opaque-grant")
                                    .build(),
                            observer);

                    assertThat(StatusProto.fromThrowable(observer.error).getCode())
                            .isEqualTo(io.grpc.Status.Code.PERMISSION_DENIED.value());
                    verifyNoInteractions(getKycFile);
                } finally {
                    context.detach(previous);
                }

                context = Context.current()
                        .withValue(
                                GrpcSecurityContext.AUTHENTICATION,
                                new TestingAuthenticationToken("reviewer", null, "ROLE_BOARD"));
                previous = context.attach();
                try {
                    RecordingObserver<KycFile> observer = new RecordingObserver<>();
                    service.getKycFile(
                            GetKycFileRequest.newBuilder()
                                    .setKycFileId(FILE_ID.toString())
                                    .build(),
                            observer);

                    assertThat(StatusProto.fromThrowable(observer.error)
                                    .getDetailsList()
                                    .getFirst()
                                    .unpack(ErrorInfo.class)
                                    .getReason())
                            .isEqualTo("SUPERVISION_GRANT_INVALID");
                    verifyNoInteractions(getKycFile);
                } finally {
                    context.detach(previous);
                }
            }

            @Override
            public com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto get(
                    UUID fileId, String actorSub, String actorRole, String supervisionGrantId) {
                suppliedGrant[0] = supervisionGrantId;
                throw new DomainException(ErrorCode.SUPERVISION_GRANT_INVALID, "grant detail");
            }
        };
        KycReviewGrpcService service = new KycReviewGrpcService(
                mock(ListSupervisionKycFilesUseCase.class), getKycFile, mock(RequestDocumentDownloadUseCase.class));
        var authentication = new TestingAuthenticationToken("reviewer", null, "ROLE_EXTERNAL_CONSULTANT");
        Context context = Context.current().withValue(GrpcSecurityContext.AUTHENTICATION, authentication);
        Context previous = context.attach();
        try {
            RecordingObserver<KycFile> observer = new RecordingObserver<>();
            service.getKycFile(
                    GetKycFileRequest.newBuilder()
                            .setKycFileId(FILE_ID.toString())
                            .setSupervision("grant-opaque")
                            .build(),
                    observer);

            assertThat(suppliedGrant[0]).isEqualTo("grant-opaque");
            assertThat(observer.error).isInstanceOf(StatusRuntimeException.class);
            Status status = StatusProto.fromThrowable(observer.error);
            assertThat(status.getCode()).isEqualTo(io.grpc.Status.Code.PERMISSION_DENIED.value());
            assertThat(status.getMessage()).doesNotContain("grant detail");
            assertThat(status.getDetailsList()
                            .getFirst()
                            .unpack(ErrorInfo.class)
                            .getReason())
                    .isEqualTo("SUPERVISION_GRANT_INVALID");
        } finally {
            context.detach(previous);
        }
    }

    private static final class RecordingObserver<T> implements StreamObserver<T> {
        private Throwable error;
        private T value;

        @Override
        public void onNext(T value) {
            this.value = value;
        }

        @Override
        public void onError(Throwable failure) {
            error = failure;
        }

        @Override
        public void onCompleted() {}
    }
}

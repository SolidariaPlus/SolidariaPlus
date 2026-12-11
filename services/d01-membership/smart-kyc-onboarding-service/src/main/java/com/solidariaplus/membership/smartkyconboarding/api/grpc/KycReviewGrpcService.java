package com.solidariaplus.membership.smartkyconboarding.api.grpc;

import com.google.protobuf.Any;
import com.google.rpc.ErrorInfo;
import com.solidariaplus.membership.smartkyconboarding.application.dto.BondOpinionDto;
import com.solidariaplus.membership.smartkyconboarding.application.dto.ConfirmedIdentityDto;
import com.solidariaplus.membership.smartkyconboarding.application.dto.DocumentDto;
import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.GetKycFileUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ListSupervisionKycFilesUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.RequestDocumentDownloadUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.query.ListSupervisionKycFilesQuery;
import com.solidariaplus.membership.smartkyconboarding.application.query.RequestDocumentDownloadQuery;
import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.AccessChannel;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.protobuf.StatusProto;
import io.grpc.stub.StreamObserver;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/** gRPC adapter for the read-only KycReviewService contract. */
@Service
public final class KycReviewGrpcService extends KycReviewServiceGrpc.KycReviewServiceImplBase {
    private final ListSupervisionKycFilesUseCase listKycFiles;
    private final GetKycFileUseCase getKycFile;
    private final RequestDocumentDownloadUseCase documentDownload;

    public KycReviewGrpcService(
            ListSupervisionKycFilesUseCase listKycFiles,
            GetKycFileUseCase getKycFile,
            RequestDocumentDownloadUseCase documentDownload) {
        this.listKycFiles = listKycFiles;
        this.getKycFile = getKycFile;
        this.documentDownload = documentDownload;
    }

    @Override
    public void listKycFiles(ListKycFilesRequest request, StreamObserver<ListKycFilesResponse> observer) {
        execute(observer, () -> {
            Authentication actor = requireReviewer();
            String grantId = requiredGrant(request.getSupervision());
            var result = listKycFiles.list(new ListSupervisionKycFilesQuery(
                    actor.getName(),
                    grantId,
                    null,
                    null,
                    null,
                    null,
                    Math.max(0, request.getPage()),
                    boundedRange(request.getRange())));
            ListKycFilesResponse.Builder response =
                    ListKycFilesResponse.newBuilder().setTotalCount(result.totalCount());
            result.content().stream().map(KycReviewGrpcService::toProto).forEach(response::addKycFiles);
            if (result.nextPageToken() != null) {
                response.setNextPageToken(result.nextPageToken());
            }
            return response.build();
        });
    }

    @Override
    public void getKycFile(GetKycFileRequest request, StreamObserver<KycFile> observer) {
        execute(observer, () -> {
            Authentication actor = requireReviewer();
            var dto = getKycFile.get(
                    parseUuid(request.getKycFileId()),
                    actor.getName(),
                    actorRole(actor),
                    requiredGrant(request.getSupervision()));
            return toProto(dto);
        });
    }

    @Override
    public void getDocumentDownload(GetDocumentDownloadRequest request, StreamObserver<Download> observer) {
        execute(observer, () -> {
            Authentication actor = requireReviewer();
            var dto = documentDownload.request(new RequestDocumentDownloadQuery(
                    parseUuid(request.getDocumentId()),
                    actor.getName(),
                    actorRole(actor),
                    AccessChannel.GRPC,
                    requiredGrant(request.getSupervision())));
            return Download.newBuilder()
                    .setDownloadUrl(dto.downloadUrl())
                    .setExpiresAt(dto.expiresAt().toString())
                    .setDocumentId(dto.documentId().toString())
                    .build();
        });
    }

    private static Authentication requireReviewer() {
        Authentication actor = GrpcSecurityContext.AUTHENTICATION.get();
        if (actor == null || !actor.isAuthenticated()) {
            throw status("UNAUTHENTICATED", Status.Code.UNAUTHENTICATED);
        }
        String role = actorRole(actor);
        if (!"BOARD".equals(role) && !"EXTERNAL_CONSULTANT".equals(role)) {
            throw status(ErrorCode.FORBIDDEN, Status.Code.PERMISSION_DENIED);
        }
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(actor);
        SecurityContextHolder.setContext(context);
        return actor;
    }

    private static String actorRole(Authentication actor) {
        return actor.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> authority.substring("ROLE_".length()))
                .filter(role -> role.equals("BOARD") || role.equals("EXTERNAL_CONSULTANT"))
                .findFirst()
                .orElseThrow(() -> status(ErrorCode.FORBIDDEN, Status.Code.PERMISSION_DENIED));
    }

    private static int boundedRange(int range) {
        return Math.max(1, Math.min(range == 0 ? 20 : range, 100));
    }

    private static UUID parseUuid(String value) {
        try {
            UUID uuid = UUID.fromString(value);
            if (uuid.version() != 7) {
                throw new IllegalArgumentException();
            }
            return uuid;
        } catch (IllegalArgumentException invalid) {
            throw status(ErrorCode.VALIDATION_FAILED, Status.Code.INVALID_ARGUMENT);
        }
    }

    private static String requiredGrant(String value) {
        if (value == null || value.isBlank()) {
            throw status(ErrorCode.SUPERVISION_GRANT_INVALID, Status.Code.PERMISSION_DENIED);
        }
        return value;
    }

    private static KycFile toProto(KycFileDto file) {
        KycFile.Builder result = KycFile.newBuilder()
                .setKycFileId(file.kycFileId().toString())
                .setMemberId(file.memberId().toString())
                .setStatus(file.status())
                .setExtractionMode(file.extractionMode())
                .setOpenedBySub(file.openedBySub())
                .setOpenedAt(file.openedAt().toString())
                .setUpdatedAt(file.updatedAt().toString())
                .setVersion(file.version());
        file.documents().stream().map(KycReviewGrpcService::toProto).forEach(result::addDocuments);
        if (file.identity() != null) {
            result.setIdentity(toProto(file.identity()));
        }
        if (file.opinion() != null) {
            result.setOpinion(toProto(file.opinion()));
        }
        return result.build();
    }

    private static Document toProto(DocumentDto document) {
        Document.Builder result = Document.newBuilder()
                .setDocumentId(document.documentId().toString())
                .setDocType(document.docType())
                .setStatus(document.status())
                .setS3Key(document.s3Key())
                .setSha256(document.sha256())
                .addAllMismatches(document.mismatches())
                .addAllReaders(document.readers())
                .setAttempts(document.attempts());
        if (document.faceSimilarity() != null) {
            result.setFaceSimilarity(document.faceSimilarity());
        }
        if (document.processedAt() != null) {
            result.setProcessedAt(document.processedAt().toString());
        }
        return result.build();
    }

    private static ConfirmedIdentity toProto(ConfirmedIdentityDto identity) {
        return ConfirmedIdentity.newBuilder()
                .setNames(identity.names())
                .setIdNumber(identity.idNumber())
                .setBirthDate(identity.birthDate().toString())
                .setExpiryDate(identity.expiryDate().toString())
                .setCheckDigitValid(identity.checkDigitValid())
                .setConfirmedBySub(identity.confirmedBySub())
                .setConfirmedAt(identity.confirmedAt().toString())
                .build();
    }

    private static BondOpinion toProto(BondOpinionDto opinion) {
        BondOpinion.Builder result = BondOpinion.newBuilder()
                .setProposal(opinion.proposal())
                .setRuleSetVersion(opinion.ruleSetVersion())
                .addAllReasonCodes(opinion.reasonCodes())
                .setProposedAt(opinion.proposedAt().toString());
        if (opinion.decision() != null) {
            result.setDecision(opinion.decision());
        }
        if (opinion.decidedBySub() != null) {
            result.setDecidedBySub(opinion.decidedBySub());
        }
        if (opinion.decidedAt() != null) {
            result.setDecidedAt(opinion.decidedAt().toString());
        }
        return result.build();
    }

    private static void execute(StreamObserver<?> observer, ThrowingSupplier<?> action) {
        try {
            Object response = action.get();
            @SuppressWarnings("unchecked")
            StreamObserver<Object> typedObserver = (StreamObserver<Object>) observer;
            typedObserver.onNext(response);
            typedObserver.onCompleted();
        } catch (RuntimeException failure) {
            observer.onError(toStatus(failure));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static Throwable toStatus(Throwable failure) {
        if (failure instanceof StatusRuntimeException statusException) {
            return statusException;
        }
        if (failure instanceof DomainException domain) {
            Status.Code grpcCode = grpcCode(domain.errorCode());
            return status(domain.errorCode(), grpcCode);
        }
        if (failure instanceof AccessDeniedException) {
            return status(ErrorCode.FORBIDDEN, Status.Code.PERMISSION_DENIED);
        }
        if (failure instanceof AuthenticationException) {
            return status("UNAUTHENTICATED", Status.Code.UNAUTHENTICATED);
        }
        return status(ErrorCode.DEPENDENCY_UNAVAILABLE, Status.Code.UNAVAILABLE);
    }

    private static Status.Code grpcCode(ErrorCode code) {
        return switch (code) {
            case NOT_FOUND, KYC_FILE_NOT_FOUND -> Status.Code.NOT_FOUND;
            case VALIDATION_FAILED, IDENTITY_NUMBER_INVALID -> Status.Code.INVALID_ARGUMENT;
            case FORBIDDEN, SUPERVISION_GRANT_INVALID -> Status.Code.PERMISSION_DENIED;
            case CONCURRENT_MODIFICATION -> Status.Code.ABORTED;
            case DEADLINE_EXCEEDED -> Status.Code.DEADLINE_EXCEEDED;
            case DEPENDENCY_UNAVAILABLE -> Status.Code.UNAVAILABLE;
            case RATE_LIMITED -> Status.Code.RESOURCE_EXHAUSTED;
            default -> Status.Code.FAILED_PRECONDITION;
        };
    }

    private static StatusRuntimeException status(ErrorCode code, Status.Code grpcCode) {
        return status(code.code(), grpcCode);
    }

    private static StatusRuntimeException status(String errorCode, Status.Code grpcCode) {
        com.google.rpc.Status richStatus = com.google.rpc.Status.newBuilder()
                .setCode(grpcCode.value())
                .setMessage("The request could not be completed.")
                .addDetails(Any.pack(ErrorInfo.newBuilder()
                        .setReason(errorCode)
                        .setDomain("solidariaplus.membership.kyc")
                        .build()))
                .build();
        return StatusProto.toStatusRuntimeException(richStatus);
    }

    @FunctionalInterface
    private interface ThrowingSupplier<T> {
        T get();
    }
}

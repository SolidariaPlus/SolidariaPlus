package com.solidariaplus.membership.smartkyconboarding.application.service;

import com.solidariaplus.membership.smartkyconboarding.application.dto.DocumentDownloadDto;
import com.solidariaplus.membership.smartkyconboarding.application.observability.KycMetrics;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.RequestDocumentDownloadUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.query.RequestDocumentDownloadQuery;
import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.AccessChannel;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ActorRole;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentAccessAuthorization;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.AuditRecordOutboxPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.ClockPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.CurrentActorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.DocumentStoragePresignPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.IdGeneratorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepositoryPort;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public final class RequestDocumentDownloadService implements RequestDocumentDownloadUseCase {
    private static final Duration DOWNLOAD_URL_VALIDITY = Duration.ofMinutes(5);

    private final KycFileRepositoryPort repository;
    private final AuditRecordOutboxPort auditOutbox;
    private final DocumentStoragePresignPort storage;
    private final IdGeneratorPort idGenerator;
    private final CurrentActorPort currentActor;
    private final ClockPort clock;
    private final KycMetrics metrics;

    public RequestDocumentDownloadService(
            KycFileRepositoryPort repository,
            AuditRecordOutboxPort auditOutbox,
            DocumentStoragePresignPort storage,
            IdGeneratorPort idGenerator,
            CurrentActorPort currentActor,
            ClockPort clock,
            KycMetrics metrics) {
        this.repository = repository;
        this.auditOutbox = auditOutbox;
        this.storage = storage;
        this.idGenerator = idGenerator;
        this.currentActor = currentActor;
        this.clock = clock;
        this.metrics = metrics;
    }

    @Override
    public DocumentDownloadDto getDownloadUrl(UUID documentId, String actorSub, String actorRole) {
        return request(new RequestDocumentDownloadQuery(documentId, actorSub, actorRole, AccessChannel.GRAPHQL, null));
    }

    @Override
    public DocumentDownloadDto request(RequestDocumentDownloadQuery query) {
        String subject = query.actorSub() == null
                ? currentActor.actorSub().orElseThrow(() -> new DomainException(ErrorCode.FORBIDDEN, "Actor required"))
                : query.actorSub();
        String roleName = query.actorRole() == null
                ? currentActor
                        .actorRole()
                        .orElseThrow(() -> new DomainException(ErrorCode.FORBIDDEN, "Actor role required"))
                : query.actorRole();
        ActorRole role = parseRole(roleName);
        AccessChannel channel = query.channel() == null ? AccessChannel.GRAPHQL : query.channel();
        KycFile file = repository
                .findByDocumentId(query.documentId())
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "Document not found"));
        Instant accessedAt = clock.now();
        if (channel == AccessChannel.GRPC) {
            if (!currentActor.actorSub().filter(subject::equals).isPresent()
                    || !currentActor.actorRole().filter(roleName::equals).isPresent()
                    || query.grantId() == null
                    || query.grantId().isBlank()
                    || !currentActor.hasValidSupervisionGrant(subject, query.grantId(), file.memberId(), accessedAt)) {
                throw new DomainException(ErrorCode.SUPERVISION_GRANT_INVALID, "A valid supervision grant is required");
            }
        }
        DocumentAccessAuthorization authorization = DocumentAccessAuthorization.authorize(
                file,
                query.documentId(),
                subject,
                role,
                channel,
                query.grantId(),
                accessedAt,
                idGenerator.newUuidV7(),
                idGenerator.newUuidV7());

        try {
            auditOutbox.append(authorization);
        } catch (RuntimeException exception) {
            metrics.accessRecordFailed();
            throw exception;
        }
        URI downloadUrl = storage.presignDownload(authorization, DOWNLOAD_URL_VALIDITY);
        return new DocumentDownloadDto(
                query.documentId(), downloadUrl.toString(), accessedAt.plus(DOWNLOAD_URL_VALIDITY));
    }

    private static ActorRole parseRole(String role) {
        try {
            return ActorRole.valueOf(role);
        } catch (IllegalArgumentException exception) {
            throw new DomainException(ErrorCode.FORBIDDEN, "Actor role is not permitted");
        }
    }
}

package com.solidariaplus.membership.smartkyconboarding.application.service;

import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ListSupervisionKycFilesUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.query.ListSupervisionKycFilesQuery;
import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.CurrentActorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepositoryPort;
import java.time.Instant;

public final class ListSupervisionKycFilesService implements ListSupervisionKycFilesUseCase {
    private static final int MAX_PAGE_SIZE = 200;

    private final KycFileRepositoryPort repository;
    private final CurrentActorPort currentActor;

    public ListSupervisionKycFilesService(KycFileRepositoryPort repository) {
        this(repository, new CurrentActorPort() {
            @Override
            public java.util.Optional<String> actorSub() {
                return java.util.Optional.empty();
            }

            @Override
            public java.util.Optional<String> actorRole() {
                return java.util.Optional.empty();
            }
        });
    }

    public ListSupervisionKycFilesService(KycFileRepositoryPort repository, CurrentActorPort currentActor) {
        this.repository = repository;
        this.currentActor = currentActor;
    }

    @Override
    public KycFileDto.ListPage list(String supervision, int page, int range) {
        String actorSub =
                currentActor.actorSub().orElseThrow(() -> new DomainException(ErrorCode.FORBIDDEN, "Actor required"));
        return list(new ListSupervisionKycFilesQuery(actorSub, supervision, null, null, null, null, page, range));
    }

    @Override
    public KycFileDto.ListPage list(ListSupervisionKycFilesQuery query) {
        if (query.page() < 0
                || query.pageSize() < 1
                || query.pageSize() > MAX_PAGE_SIZE
                || (query.fromInclusive() != null
                        && query.toExclusive() != null
                        && !query.fromInclusive().isBefore(query.toExclusive()))) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Supervision page or date range is invalid");
        }
        String supervision = query.supervision();
        if (query.grantId() != null) {
            String authenticatedSub = currentActor
                    .actorSub()
                    .orElseThrow(() -> new DomainException(ErrorCode.FORBIDDEN, "Actor required"));
            String authenticatedRole = currentActor
                    .actorRole()
                    .orElseThrow(() -> new DomainException(ErrorCode.FORBIDDEN, "Actor role required"));
            if (!authenticatedSub.equals(query.supervision())
                    || (!authenticatedRole.equals("BOARD") && !authenticatedRole.equals("EXTERNAL_CONSULTANT"))
                    || !currentActor.hasValidSupervisionGrant(authenticatedSub, query.grantId(), Instant.now())) {
                throw new DomainException(ErrorCode.SUPERVISION_GRANT_INVALID, "A valid supervision grant is required");
            }
            supervision = query.grantId();
        }
        KycFileRepositoryPort.KycFilePage result = repository.findForSupervision(
                supervision,
                query.fromInclusive(),
                query.toExclusive(),
                query.memberId(),
                query.status(),
                query.page(),
                query.pageSize());
        return new KycFileDto.ListPage(
                result.files().stream().map(KycFileDtoMapper::from).toList(),
                result.totalCount(),
                result.nextPageToken());
    }
}

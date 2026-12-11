package com.solidariaplus.membership.smartkyconboarding.application.service;

import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ListSupervisionKycFilesUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.query.ListSupervisionKycFilesQuery;
import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepositoryPort;

public final class ListSupervisionKycFilesService implements ListSupervisionKycFilesUseCase {
    private static final int MAX_PAGE_SIZE = 100;

    private final KycFileRepositoryPort repository;

    public ListSupervisionKycFilesService(KycFileRepositoryPort repository) {
        this.repository = repository;
    }

    @Override
    public KycFileDto.ListPage list(String supervision, int page, int range) {
        return list(new ListSupervisionKycFilesQuery(supervision, null, null, page, range));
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
        KycFileRepositoryPort.KycFilePage result = repository.findForSupervision(
                query.supervision(), query.fromInclusive(), query.toExclusive(), query.page(), query.pageSize());
        return new KycFileDto.ListPage(
                result.files().stream().map(KycFileDtoMapper::from).toList(),
                result.totalCount(),
                result.nextPageToken());
    }
}

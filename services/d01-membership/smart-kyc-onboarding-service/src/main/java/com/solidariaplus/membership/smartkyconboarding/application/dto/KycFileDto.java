package com.solidariaplus.membership.smartkyconboarding.application.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record KycFileDto(
        UUID kycFileId,
        UUID memberId,
        String status,
        String extractionMode,
        String openedBySub,
        Instant openedAt,
        Instant updatedAt,
        int version,
        List<DocumentDto> documents,
        ConfirmedIdentityDto identity,
        BondOpinionDto opinion) {

    public record ListPage(List<KycFileDto> content, int totalCount, String nextPageToken) {}
}

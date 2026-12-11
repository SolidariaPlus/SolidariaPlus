package com.solidariaplus.membership.smartkyconboarding.api.graphql;

import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record GraphQLKycFile(
        UUID kycFileId,
        UUID memberId,
        String status,
        String extractionMode,
        String openedBySub,
        Instant openedAt,
        Instant updatedAt,
        int version,
        List<GraphQLDocument> documents,
        GraphQLConfirmedIdentity identity,
        GraphQLBondOpinion opinion) {

    public static GraphQLKycFile from(KycFileDto dto) {
        return new GraphQLKycFile(
                dto.kycFileId(),
                dto.memberId(),
                dto.status(),
                dto.extractionMode(),
                dto.openedBySub(),
                dto.openedAt(),
                dto.updatedAt(),
                dto.version(),
                dto.documents() != null
                        ? dto.documents().stream().map(GraphQLDocument::from).toList()
                        : List.of(),
                dto.identity() != null ? GraphQLConfirmedIdentity.from(dto.identity()) : null,
                dto.opinion() != null ? GraphQLBondOpinion.from(dto.opinion()) : null);
    }
}

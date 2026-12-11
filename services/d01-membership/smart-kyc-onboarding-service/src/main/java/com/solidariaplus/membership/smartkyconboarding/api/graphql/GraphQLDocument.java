package com.solidariaplus.membership.smartkyconboarding.api.graphql;

import com.solidariaplus.membership.smartkyconboarding.application.dto.DocumentDto;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record GraphQLDocument(
        UUID documentId,
        String docType,
        String status,
        String s3Key,
        String sha256,
        List<String> mismatches,
        Double faceSimilarity,
        List<String> readers,
        int attempts,
        Instant processedAt) {

    public static GraphQLDocument from(DocumentDto dto) {
        return new GraphQLDocument(
                dto.documentId(),
                dto.docType(),
                dto.status(),
                dto.s3Key(),
                dto.sha256(),
                dto.mismatches(),
                dto.faceSimilarity(),
                dto.readers(),
                dto.attempts(),
                dto.processedAt());
    }
}

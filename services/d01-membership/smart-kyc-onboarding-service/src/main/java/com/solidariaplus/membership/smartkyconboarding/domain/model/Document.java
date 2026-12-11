package com.solidariaplus.membership.smartkyconboarding.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record Document(
        UUID documentId,
        String docType,
        String status,
        String s3Key,
        String sha256,
        List<String> mismatches,
        Double faceSimilarity,
        List<String> readers,
        int attempts,
        Instant processedAt) {}

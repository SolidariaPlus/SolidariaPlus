package com.solidariaplus.membership.smartkyconboarding.application.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record DocumentDto(
        UUID documentId,
        String docType,
        String status,
        String s3Key,
        String sha256,
        List<String> mismatches,
        Double faceSimilarity,
        List<String> readers,
        int attempts,
        Instant processedAt,
        String uploadUrl,
        Instant uploadUrlExpiresAt) {}

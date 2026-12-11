package com.solidariaplus.membership.smartkyconboarding.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * KYC file aggregate root. Framework-free domain model.
 */
public record KycFile(
        UUID kycFileId,
        UUID memberId,
        String status,
        String extractionMode,
        String openedBySub,
        Instant openedAt,
        Instant updatedAt,
        int version,
        List<Document> documents,
        ConfirmedIdentity identity,
        BondOpinion opinion) {}

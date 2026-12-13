package com.solidariaplus.membership.smartkyconboarding.api.graphql;

import java.time.Instant;
import java.util.UUID;

public record GraphQLDocumentDownload(UUID documentId, String downloadUrl, Instant expiresAt) {}

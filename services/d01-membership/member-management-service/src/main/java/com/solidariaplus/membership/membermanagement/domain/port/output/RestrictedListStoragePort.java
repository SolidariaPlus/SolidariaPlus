package com.solidariaplus.membership.membermanagement.domain.port.output;

import java.time.Instant;
import java.util.UUID;

public interface RestrictedListStoragePort {
    String generatePresignedUploadUrl(String filename, String contentType, UUID listId, Instant expiresAt);
}

package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class RestrictedListUploadRequest {
    private final String presignedUrl;
    private final UUID listId;
    private final Instant expiresAt;

    public RestrictedListUploadRequest(String presignedUrl, UUID listId, Instant expiresAt) {
        this.presignedUrl = Objects.requireNonNull(presignedUrl);
        this.listId = Objects.requireNonNull(listId);
        this.expiresAt = Objects.requireNonNull(expiresAt);
    }

    public String getPresignedUrl() {
        return presignedUrl;
    }

    public UUID getListId() {
        return listId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        RestrictedListUploadRequest that = (RestrictedListUploadRequest) o;
        return Objects.equals(presignedUrl, that.presignedUrl)
                && Objects.equals(listId, that.listId)
                && Objects.equals(expiresAt, that.expiresAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(presignedUrl, listId, expiresAt);
    }
}

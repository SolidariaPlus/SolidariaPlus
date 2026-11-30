package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class RestrictedList {
    private final UUID listId;
    private final String name;
    private final String description;
    private final String s3Key;
    private final Instant uploadedAt;
    private final UUID uploadedBySub;

    public RestrictedList(
            UUID listId, String name, String description, String s3Key, Instant uploadedAt, UUID uploadedBySub) {
        this.listId = Objects.requireNonNull(listId);
        this.name = Objects.requireNonNull(name);
        this.description = description;
        this.s3Key = Objects.requireNonNull(s3Key);
        this.uploadedAt = Objects.requireNonNull(uploadedAt);
        this.uploadedBySub = Objects.requireNonNull(uploadedBySub);
    }

    public UUID getListId() {
        return listId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getS3Key() {
        return s3Key;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }

    public UUID getUploadedBySub() {
        return uploadedBySub;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        RestrictedList that = (RestrictedList) o;
        return Objects.equals(listId, that.listId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(listId);
    }
}

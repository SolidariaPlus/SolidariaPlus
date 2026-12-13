package com.solidariaplus.membership.smartkyconboarding.domain.model;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import java.util.UUID;

public final class UuidV7 {
    private UuidV7() {}

    public static UUID require(UUID value, String fieldName) {
        if (value == null || value.version() != 7) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, fieldName + " must be a UUIDv7");
        }
        return value;
    }
}

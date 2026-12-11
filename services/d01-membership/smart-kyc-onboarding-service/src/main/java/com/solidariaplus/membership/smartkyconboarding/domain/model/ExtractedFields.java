package com.solidariaplus.membership.smartkyconboarding.domain.model;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import java.time.Instant;

/** Plain, unencrypted extraction values; encryption is an outbound-adapter concern. */
public record ExtractedFields(String names, String idNumber, Instant birthDate, Instant expiryDate) {
    public ExtractedFields {
        if (names == null || names.isBlank() || idNumber == null || birthDate == null || expiryDate == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "All extracted identity fields are required");
        }
    }
}

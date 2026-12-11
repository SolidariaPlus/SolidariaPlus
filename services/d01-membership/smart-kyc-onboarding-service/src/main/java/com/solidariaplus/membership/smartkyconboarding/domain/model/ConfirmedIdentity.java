package com.solidariaplus.membership.smartkyconboarding.domain.model;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import java.time.Instant;

public record ConfirmedIdentity(
        String names,
        String idNumber,
        Instant birthDate,
        Instant expiryDate,
        boolean checkDigitValid,
        String confirmedBySub,
        Instant confirmedAt) {

    public ConfirmedIdentity {
        if (names == null
                || names.isBlank()
                || idNumber == null
                || birthDate == null
                || expiryDate == null
                || confirmedBySub == null
                || confirmedBySub.isBlank()
                || confirmedAt == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Confirmed identity fields are required");
        }
        if (!checkDigitValid || !IdentityNumberRules.isValid(idNumber)) {
            throw new DomainException(ErrorCode.IDENTITY_NUMBER_INVALID, "Ecuadorian identity number is invalid");
        }
    }

    public static ConfirmedIdentity confirm(ExtractedFields fields, String actorSub, Instant at) {
        return new ConfirmedIdentity(
                fields.names(),
                fields.idNumber(),
                fields.birthDate(),
                fields.expiryDate(),
                IdentityNumberRules.isValid(fields.idNumber()),
                actorSub,
                at);
    }
}

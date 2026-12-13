package com.solidariaplus.membership.smartkyconboarding.api.graphql;

import com.solidariaplus.membership.smartkyconboarding.application.dto.ConfirmedIdentityDto;
import java.time.Instant;

public record GraphQLConfirmedIdentity(
        String names,
        String idNumber,
        Instant birthDate,
        Instant expiryDate,
        boolean checkDigitValid,
        String confirmedBySub,
        Instant confirmedAt) {

    public static GraphQLConfirmedIdentity from(ConfirmedIdentityDto dto) {
        return new GraphQLConfirmedIdentity(
                dto.names(),
                dto.idNumber(),
                dto.birthDate(),
                dto.expiryDate(),
                dto.checkDigitValid(),
                dto.confirmedBySub(),
                dto.confirmedAt());
    }
}

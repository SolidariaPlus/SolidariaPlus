package com.solidariaplus.membership.smartkyconboarding.application.dto;

import java.time.Instant;

public record ConfirmedIdentityDto(
        String names,
        String idNumber,
        Instant birthDate,
        Instant expiryDate,
        boolean checkDigitValid,
        String confirmedBySub,
        Instant confirmedAt) {}

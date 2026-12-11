package com.solidariaplus.membership.smartkyconboarding.domain.model;

import java.time.Instant;

public record ConfirmedIdentity(
        String names,
        String idNumber,
        Instant birthDate,
        Instant expiryDate,
        boolean checkDigitValid,
        String confirmedBySub,
        Instant confirmedAt) {}

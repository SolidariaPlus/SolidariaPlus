package com.solidariaplus.membership.smartkyconboarding.api.graphql.input;

import java.time.Instant;
import java.util.UUID;

public record ConfirmExtractedFieldsInput(
        UUID kycFileId,
        String names,
        String idNumber,
        Instant birthDate,
        Instant expiryDate,
        boolean checkDigitValid) {}

package com.solidariaplus.membership.smartkyconboarding.application.command;

import java.time.Instant;
import java.util.UUID;

public record ConfirmExtractedFieldsCommand(
        UUID kycFileId,
        String names,
        String idNumber,
        Instant birthDate,
        Instant expiryDate,
        boolean checkDigitValid,
        String actorSub) {}

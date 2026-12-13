package com.solidariaplus.membership.smartkyconboarding.application.command;

import java.time.Instant;
import java.util.UUID;

public record ManualDocumentCaptureCommand(
        UUID kycFileId,
        UUID documentId,
        String names,
        String idNumber,
        Instant birthDate,
        Instant expiryDate,
        String actorSub) {}

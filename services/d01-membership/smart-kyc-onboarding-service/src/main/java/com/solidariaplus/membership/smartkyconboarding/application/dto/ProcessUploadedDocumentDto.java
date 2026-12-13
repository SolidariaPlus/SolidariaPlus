package com.solidariaplus.membership.smartkyconboarding.application.dto;

public record ProcessUploadedDocumentDto(Outcome outcome, KycFileDto kycFile) {
    public enum Outcome {
        PROCESSED,
        READY_FOR_REVIEW,
        MANUAL_CAPTURE_REQUIRED,
        DUPLICATE_SUPPRESSED
    }
}

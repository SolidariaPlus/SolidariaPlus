package com.solidariaplus.membership.smartkyconboarding.domain.service;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentMismatch;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractedFields;
import java.util.EnumSet;
import java.util.Set;

/** Reconciles Nova Lite and Textract values without choosing either as authoritative. */
public final class ExtractionCrossCheck {
    private ExtractionCrossCheck() {}

    public static Set<DocumentMismatch> mismatches(ExtractedFields novaLite, ExtractedFields textract) {
        if (novaLite == null || textract == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Both extraction results are required");
        }
        EnumSet<DocumentMismatch> mismatches = EnumSet.noneOf(DocumentMismatch.class);
        if (!normalize(novaLite.names()).equals(normalize(textract.names()))) {
            mismatches.add(DocumentMismatch.NAME);
        }
        if (!normalize(novaLite.idNumber()).equals(normalize(textract.idNumber()))) {
            mismatches.add(DocumentMismatch.ID_NUMBER);
        }
        if (!novaLite.birthDate().equals(textract.birthDate())) {
            mismatches.add(DocumentMismatch.BIRTH_DATE);
        }
        if (!novaLite.expiryDate().equals(textract.expiryDate())) {
            mismatches.add(DocumentMismatch.EXPIRY_DATE);
        }
        return Set.copyOf(mismatches);
    }

    private static String normalize(String value) {
        return value.trim().replaceAll("\\s+", " ").toUpperCase(java.util.Locale.ROOT);
    }
}

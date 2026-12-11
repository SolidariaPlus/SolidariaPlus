package com.solidariaplus.membership.smartkyconboarding.domain.model;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;

public record DocumentSlot(DocumentType type, Document document) {
    public DocumentSlot {
        if (type == null || document == null || type != document.docType()) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Document slot type must match its document");
        }
    }
}

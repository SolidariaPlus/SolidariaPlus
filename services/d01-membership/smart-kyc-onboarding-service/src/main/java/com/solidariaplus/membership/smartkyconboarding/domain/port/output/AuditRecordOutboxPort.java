package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentAccessAuthorization;

public interface AuditRecordOutboxPort {
    /**
     * Atomically persists the AccessRecord and its audit/outbox event. A failure must leave
     * neither record committed so callers can fail closed before issuing a download URL.
     */
    void append(DocumentAccessAuthorization authorization);
}

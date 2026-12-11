package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import com.solidariaplus.membership.smartkyconboarding.domain.event.DomainEvent;
import com.solidariaplus.membership.smartkyconboarding.domain.event.KycFileReady;
import com.solidariaplus.membership.smartkyconboarding.domain.model.AuditRecord;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KycFileRepositoryPort {
    /** Persists the file and all of its initial document slots as one operation. */
    KycFile saveNewFileWithSlots(KycFile kycFile);

    /**
     * Saves the aggregate only if the stored version equals {@code expectedVersion}.
     *
     * <p>Adapters must enforce this condition atomically with persistence.
     */
    KycFile save(KycFile kycFile, int expectedVersion);

    Optional<KycFile> findById(UUID fileId);

    Optional<KycFile> findByDocumentId(UUID documentId);

    boolean existsById(UUID fileId);

    /**
     * Atomically claims the contract's jobId as the idempotency key and persists its initial
     * processing state.
     * A false result means this job/document has already been claimed or completed.
     */
    boolean claimUploadedDocument(UUID jobId, KycFile processingFile, int expectedVersion);

    /** Atomically persists the ready aggregate and its KycFileReady outbox event. */
    KycFile saveReadyForReviewWithEvent(KycFile file, KycFileReady event, int expectedVersion);

    /**
     * Atomically persists a final decision, its public domain event, its audit record, and
     * any secondary-index changes required by the decision.
     */
    KycFile saveDecisionWithEvents(KycFile file, DomainEvent event, AuditRecord auditRecord, int expectedVersion);

    KycFilePage findForSupervision(
            String supervision,
            Instant fromInclusive,
            Instant toExclusive,
            UUID memberId,
            String status,
            int page,
            int pageSize);

    record KycFilePage(List<KycFile> files, int totalCount, String nextPageToken) {
        public KycFilePage {
            files = List.copyOf(files);
        }
    }
}

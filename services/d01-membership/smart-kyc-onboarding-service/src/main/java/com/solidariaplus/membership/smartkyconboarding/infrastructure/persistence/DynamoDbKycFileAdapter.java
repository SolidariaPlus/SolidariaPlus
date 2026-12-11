package com.solidariaplus.membership.smartkyconboarding.infrastructure.persistence;

import com.solidariaplus.membership.smartkyconboarding.domain.event.DomainEvent;
import com.solidariaplus.membership.smartkyconboarding.domain.event.KycFileReady;
import com.solidariaplus.membership.smartkyconboarding.domain.model.AuditRecord;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepositoryPort;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

/**
 * DynamoDB adapter for KycFileRepository.
 */
@Profile("!test")
public class DynamoDbKycFileAdapter implements KycFileRepositoryPort {

    private final DynamoDbTable<KycFileEntity> table;

    public DynamoDbKycFileAdapter(DynamoDbClient dynamoDbClient, DynamoDbEnhancedClient enhancedClient) {
        this.table = enhancedClient.table("smart-kyc-onboarding", TableSchema.fromClass(KycFileEntity.class));
    }

    @Override
    public KycFile saveNewFileWithSlots(KycFile kycFile) {
        throw new UnsupportedOperationException("DynamoDbKycFileAdapter.saveNewFileWithSlots not implemented yet");
    }

    @Override
    public KycFile save(KycFile kycFile, int expectedVersion) {
        throw new UnsupportedOperationException("DynamoDbKycFileAdapter.save not implemented yet");
    }

    @Override
    public Optional<KycFile> findById(UUID kycFileId) {
        throw new UnsupportedOperationException("DynamoDbKycFileAdapter.findById not implemented yet");
    }

    @Override
    public Optional<KycFile> findByDocumentId(UUID documentId) {
        throw new UnsupportedOperationException("DynamoDbKycFileAdapter.findByDocumentId not implemented yet");
    }

    @Override
    public boolean existsById(UUID kycFileId) {
        throw new UnsupportedOperationException("DynamoDbKycFileAdapter.existsById not implemented yet");
    }

    @Override
    public boolean claimUploadedDocument(UUID jobId, KycFile processingFile, int expectedVersion) {
        throw new UnsupportedOperationException("DynamoDbKycFileAdapter.claimUploadedDocument not implemented yet");
    }

    @Override
    public KycFile saveReadyForReviewWithEvent(KycFile file, KycFileReady event, int expectedVersion) {
        throw new UnsupportedOperationException(
                "DynamoDbKycFileAdapter.saveReadyForReviewWithEvent not implemented yet");
    }

    @Override
    public KycFile saveDecisionWithEvents(
            KycFile file, DomainEvent event, AuditRecord auditRecord, int expectedVersion) {
        throw new UnsupportedOperationException("DynamoDbKycFileAdapter.saveDecisionWithEvents not implemented yet");
    }

    @Override
    public KycFilePage findForSupervision(
            String supervision,
            Instant fromInclusive,
            Instant toExclusive,
            UUID memberId,
            String status,
            int page,
            int pageSize) {
        throw new UnsupportedOperationException("DynamoDbKycFileAdapter.findForSupervision not implemented yet");
    }
}

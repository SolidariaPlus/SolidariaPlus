package com.solidariaplus.membership.smartkyconboarding.infrastructure.persistence;

import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepositoryPort;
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
    public KycFile save(KycFile kycFile, int expectedVersion) {
        throw new UnsupportedOperationException("DynamoDbKycFileAdapter.save not implemented yet");
    }

    @Override
    public Optional<KycFile> findById(UUID kycFileId) {
        throw new UnsupportedOperationException("DynamoDbKycFileAdapter.findById not implemented yet");
    }

    @Override
    public boolean existsById(UUID kycFileId) {
        throw new UnsupportedOperationException("DynamoDbKycFileAdapter.existsById not implemented yet");
    }
}

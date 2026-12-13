package com.solidariaplus.membership.smartkyconboarding;

import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ConfirmExtractedFieldsUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.DecideBondUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.GetDocumentDownloadUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.GetKycFileUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ListSupervisionKycFilesUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.OpenKycFileUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ProcessUploadedDocumentUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.RequestDocumentDownloadUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.query.ListSupervisionKycFilesQuery;
import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.EncryptionService;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycEventOutboxPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepositoryPort;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Test configuration providing stub beans so the Spring context loads for {@code contextLoads()}.
 */
@Configuration
public class TestConfig {

    @Bean
    @Primary
    public KycFileRepositoryPort kycFileRepositoryPort() {
        return new KycFileRepositoryPort() {
            public KycFile saveNewFileWithSlots(KycFile kycFile) {
                return kycFile;
            }

            public KycFile save(KycFile kycFile, int expectedVersion) {
                return kycFile;
            }

            public Optional<KycFile> findById(UUID kycFileId) {
                return Optional.empty();
            }

            public Optional<KycFile> findByDocumentId(UUID documentId) {
                return Optional.empty();
            }

            public boolean existsById(UUID kycFileId) {
                return false;
            }

            public boolean claimUploadedDocument(UUID jobId, KycFile processingFile, int expectedVersion) {
                return true;
            }

            public KycFile saveReadyForReviewWithEvent(
                    KycFile file,
                    com.solidariaplus.membership.smartkyconboarding.domain.event.KycFileReady event,
                    int expectedVersion) {
                return file;
            }

            public KycFile saveDecisionWithEvents(
                    KycFile file,
                    com.solidariaplus.membership.smartkyconboarding.domain.event.DomainEvent event,
                    com.solidariaplus.membership.smartkyconboarding.domain.model.AuditRecord auditRecord,
                    int expectedVersion) {
                return file;
            }

            public KycFilePage findForSupervision(
                    String supervision,
                    java.time.Instant fromInclusive,
                    java.time.Instant toExclusive,
                    UUID memberId,
                    String status,
                    int page,
                    int pageSize) {
                return new KycFilePage(java.util.List.of(), 0, null);
            }
        };
    }

    @Bean
    @Primary
    public KycEventOutboxPort kycEventOutboxPort() {
        return event -> {};
    }

    @Bean
    @Primary
    public EncryptionService encryptionService() {
        return new EncryptionService() {
            public byte[] encrypt(KycFile kycFile, byte[] plaintext) {
                return plaintext;
            }

            public byte[] decrypt(KycFile kycFile, byte[] ciphertext) {
                return ciphertext;
            }
        };
    }

    @Bean
    @Primary
    public OpenKycFileUseCase openKycFileUseCase() {
        return (memberId, extractionMode, actorSub) -> {
            throw stub();
        };
    }

    @Bean
    @Primary
    public ConfirmExtractedFieldsUseCase confirmExtractedFieldsUseCase() {
        return (kycFileId, names, idNumber, birthDate, expiryDate, checkDigitValid, actorSub) -> {
            throw stub();
        };
    }

    @Bean
    @Primary
    public DecideBondUseCase decideBondUseCase() {
        return (kycFileId, bondType, decision, reasonCodes, actorSub) -> {
            throw stub();
        };
    }

    @Bean
    @Primary
    public GetKycFileUseCase getKycFileUseCase() {
        return (kycFileId, actorSub, actorRole) -> {
            throw stub();
        };
    }

    @Bean
    @Primary
    public GetDocumentDownloadUseCase getDocumentDownloadUseCase() {
        return (documentId, actorSub, actorRole) -> {
            throw stub();
        };
    }

    @Bean
    public RequestDocumentDownloadUseCase requestDocumentDownloadUseCase() {
        return new RequestDocumentDownloadUseCase() {
            public com.solidariaplus.membership.smartkyconboarding.application.dto.DocumentDownloadDto getDownloadUrl(
                    UUID documentId, String actorSub, String actorRole) {
                throw stub();
            }

            public com.solidariaplus.membership.smartkyconboarding.application.dto.DocumentDownloadDto request(
                    com.solidariaplus.membership.smartkyconboarding.application.query.RequestDocumentDownloadQuery
                            query) {
                throw stub();
            }
        };
    }

    @Bean
    @Primary
    public ProcessUploadedDocumentUseCase processUploadedDocumentUseCase() {
        return command -> {
            throw stub();
        };
    }

    @Bean
    @Primary
    public ListSupervisionKycFilesUseCase listKycFilesUseCase() {
        return new ListSupervisionKycFilesUseCase() {
            @Override
            public KycFileDto.ListPage list(String supervision, int page, int range) {
                throw stub();
            }

            @Override
            public KycFileDto.ListPage list(ListSupervisionKycFilesQuery query) {
                throw stub();
            }
        };
    }

    private DomainException stub() {
        return new DomainException(ErrorCode.NOT_FOUND, "stub");
    }
}

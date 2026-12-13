package com.solidariaplus.membership.smartkyconboarding.infrastructure.config;

import com.solidariaplus.membership.smartkyconboarding.application.observability.KycMetrics;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ConfirmExtractedFieldsUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.DecideBondUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.GetKycFileUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ListSupervisionKycFilesUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.OpenKycFileUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ProcessUploadedDocumentUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.RequestDocumentDownloadUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.service.ConfirmExtractedFieldsService;
import com.solidariaplus.membership.smartkyconboarding.application.service.DecideBondService;
import com.solidariaplus.membership.smartkyconboarding.application.service.GetKycFileService;
import com.solidariaplus.membership.smartkyconboarding.application.service.ListSupervisionKycFilesService;
import com.solidariaplus.membership.smartkyconboarding.application.service.OpenKycFileService;
import com.solidariaplus.membership.smartkyconboarding.application.service.ProcessUploadedDocumentService;
import com.solidariaplus.membership.smartkyconboarding.application.service.RequestDocumentDownloadService;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.AuditRecordOutboxPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.ClockPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.CurrentActorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.DocumentExtractionPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.DocumentStoragePresignPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.IdGeneratorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepositoryPort;
import com.solidariaplus.membership.smartkyconboarding.domain.service.BondRuleEngine;
import com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileDomainService;
import com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileFactory;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.observability.MicrometerKycMetrics;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.time.UuidV7Generator;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** Production wiring of the framework-free domain and application layers; tests use their own stubs. */
@Configuration
@Profile("!test")
class ApplicationWiring {

    @Bean
    ClockPort clockPort() {
        return Instant::now;
    }

    @Bean
    IdGeneratorPort idGeneratorPort() {
        return new UuidV7Generator();
    }

    @Bean
    KycMetrics kycMetrics(MeterRegistry registry) {
        return new MicrometerKycMetrics(registry);
    }

    @Bean
    BondRuleEngine bondRuleEngine() {
        return new BondRuleEngine();
    }

    @Bean
    KycFileDomainService kycFileDomainService(KycFileRepositoryPort repository) {
        return new KycFileDomainService(repository);
    }

    @Bean
    KycFileFactory kycFileFactory(IdGeneratorPort idGenerator) {
        return new KycFileFactory(idGenerator);
    }

    @Bean
    OpenKycFileUseCase openKycFileUseCase(
            IdGeneratorPort idGenerator,
            KycFileFactory factory,
            KycFileDomainService kycFiles,
            KycFileRepositoryPort repository,
            DocumentStoragePresignPort storage,
            ClockPort clock,
            CurrentActorPort actor,
            KycMetrics metrics) {
        return new OpenKycFileService(idGenerator, factory, kycFiles, repository, storage, clock, actor, metrics);
    }

    @Bean
    GetKycFileUseCase getKycFileUseCase(KycFileDomainService kycFiles, CurrentActorPort actor, ClockPort clock) {
        return new GetKycFileService(kycFiles, actor, clock);
    }

    @Bean
    ListSupervisionKycFilesUseCase listSupervisionKycFilesUseCase(
            KycFileRepositoryPort repository, CurrentActorPort actor) {
        return new ListSupervisionKycFilesService(repository, actor);
    }

    @Bean
    RequestDocumentDownloadUseCase requestDocumentDownloadUseCase(
            KycFileRepositoryPort repository,
            AuditRecordOutboxPort auditOutbox,
            DocumentStoragePresignPort storage,
            IdGeneratorPort idGenerator,
            CurrentActorPort actor,
            ClockPort clock,
            KycMetrics metrics) {
        return new RequestDocumentDownloadService(repository, auditOutbox, storage, idGenerator, actor, clock, metrics);
    }

    @Bean
    ProcessUploadedDocumentUseCase processUploadedDocumentUseCase(
            KycFileDomainService kycFiles,
            KycFileRepositoryPort repository,
            DocumentStoragePresignPort storage,
            DocumentExtractionPort extraction,
            BondRuleEngine bondRules,
            IdGeneratorPort idGenerator,
            ClockPort clock,
            KycMetrics metrics) {
        return new ProcessUploadedDocumentService(
                kycFiles, repository, storage, extraction, bondRules, idGenerator, clock, metrics);
    }

    @Bean
    ConfirmExtractedFieldsUseCase confirmExtractedFieldsUseCase(
            KycFileDomainService kycFiles,
            KycFileRepositoryPort repository,
            DocumentExtractionPort extraction,
            BondRuleEngine bondRules,
            CurrentActorPort actor,
            ClockPort clock,
            IdGeneratorPort idGenerator) {
        return new ConfirmExtractedFieldsService(
                kycFiles, repository, extraction, bondRules, actor, clock, idGenerator);
    }

    @Bean
    DecideBondUseCase decideBondUseCase(
            KycFileDomainService kycFiles,
            KycFileRepositoryPort repository,
            IdGeneratorPort idGenerator,
            CurrentActorPort actor,
            ClockPort clock,
            KycMetrics metrics) {
        return new DecideBondService(kycFiles, repository, idGenerator, actor, clock, metrics);
    }
}

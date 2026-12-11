package com.solidariaplus.membership.smartkyconboarding.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.event.DomainEvent;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondOpinion;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ConfirmedIdentity;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Document;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Domain layer tests to exercise the domain model and domain service (RNF-MNT-02 coverage).
 */
@DisplayName("Domain layer")
class DomainModelTest {

    private static final UUID FILE_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90");
    private static final UUID MEMBER_ID = UUID.fromString("0192e7d1-5a6b-7c8d-9e0f-1a2b3c4d5e71");
    private static final Instant NOW = Instant.parse("2026-11-25T15:20:00Z");

    @Test
    @DisplayName("KycFile record and accessors")
    void kycFileRecord() {
        KycFile file =
                new KycFile(FILE_ID, MEMBER_ID, "OPEN", "AI_ASSISTED", "sub-1", NOW, NOW, 1, List.of(), null, null);
        assertThat(file.kycFileId()).isEqualTo(FILE_ID);
        assertThat(file.memberId()).isEqualTo(MEMBER_ID);
        assertThat(file.status()).isEqualTo("OPEN");
        assertThat(file.openedBySub()).isEqualTo("sub-1");
        assertThat(file.version()).isEqualTo(1);
    }

    @Test
    @DisplayName("Document record and accessors")
    void documentRecord() {
        Document doc = new Document(
                UUID.randomUUID(),
                "IDENTITY_CARD_FRONT",
                "READY",
                "files/f1/d1",
                "sha256",
                List.of("m1"),
                0.99,
                List.of("sub-1"),
                1,
                NOW);
        assertThat(doc.documentId()).isNotNull();
        assertThat(doc.status()).isEqualTo("READY");
        assertThat(doc.faceSimilarity()).isEqualTo(0.99);
    }

    @Test
    @DisplayName("ConfirmedIdentity record and accessors")
    void confirmedIdentityRecord() {
        ConfirmedIdentity id = new ConfirmedIdentity("Juan Pérez", "12345678-9", NOW, NOW, true, "sub-1", NOW);
        assertThat(id.names()).isEqualTo("Juan Pérez");
        assertThat(id.checkDigitValid()).isTrue();
    }

    @Test
    @DisplayName("BondOpinion record and accessors")
    void bondOpinionRecord() {
        BondOpinion opinion = new BondOpinion("SAME_GUILD", "v1", List.of(), NOW, "CERTIFIED", "sub-1", NOW);
        assertThat(opinion.proposal()).isEqualTo("SAME_GUILD");
        assertThat(opinion.decision()).isEqualTo("CERTIFIED");
    }

    @Test
    @DisplayName("DomainEvent record and accessors")
    void domainEventRecord() {
        DomainEvent evt = new DomainEvent(UUID.randomUUID(), "topic", "key", NOW);
        assertThat(evt.topic()).isEqualTo("topic");
        assertThat(evt.eventKey()).isEqualTo("key");
    }

    @Test
    @DisplayName("ErrorCode values")
    void errorCodes() {
        assertThat(ErrorCode.NOT_FOUND.code()).isEqualTo("NOT_FOUND");
        assertThat(ErrorCode.SUPERVISION_GRANT_INVALID.code()).isEqualTo("SUPERVISION_GRANT_INVALID");
        assertThat(ErrorCode.ACCESS_RECORD_FAILED.code()).isEqualTo("ACCESS_RECORD_FAILED");
    }

    @Test
    @DisplayName("DomainException carries error code")
    void domainException() {
        DomainException ex = new DomainException(ErrorCode.NOT_FOUND, "not found");
        assertThat(ex.errorCode()).isEqualTo(ErrorCode.NOT_FOUND);
        assertThat(ex.getMessage()).isEqualTo("not found");
    }

    @Test
    @DisplayName("KycFileDomainService ensureNotAlreadyOpen")
    void ensureNotAlreadyOpen() {
        KycFileRepository repo = mock(KycFileRepository.class);
        when(repo.existsById(FILE_ID)).thenReturn(false);
        com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileDomainService svc =
                new com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileDomainService(repo);
        svc.ensureNotAlreadyOpen(FILE_ID); // should not throw
    }

    @Test
    @DisplayName("KycFileDomainService ensureNotAlreadyOpen throws when exists")
    void ensureNotAlreadyOpenThrows() {
        KycFileRepository repo = mock(KycFileRepository.class);
        when(repo.existsById(FILE_ID)).thenReturn(true);
        com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileDomainService svc =
                new com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileDomainService(repo);
        assertThatThrownBy(() -> svc.ensureNotAlreadyOpen(FILE_ID))
                .isInstanceOf(DomainException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.KYC_FILE_ALREADY_OPEN);
    }

    @Test
    @DisplayName("KycFileDomainService requireExists")
    void requireExists() {
        KycFileRepository repo = mock(KycFileRepository.class);
        when(repo.findById(FILE_ID)).thenReturn(Optional.empty());
        com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileDomainService svc =
                new com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileDomainService(repo);
        assertThatThrownBy(() -> svc.requireExists(FILE_ID))
                .isInstanceOf(DomainException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.KYC_FILE_NOT_FOUND);
    }
}

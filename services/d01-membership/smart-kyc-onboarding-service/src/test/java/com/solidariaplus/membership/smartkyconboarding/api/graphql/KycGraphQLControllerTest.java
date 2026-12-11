package com.solidariaplus.membership.smartkyconboarding.api.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidariaplus.membership.smartkyconboarding.api.graphql.input.DecideBondInput;
import com.solidariaplus.membership.smartkyconboarding.application.dto.BondOpinionDto;
import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ConfirmExtractedFieldsUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.DecideBondUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.GetDocumentDownloadUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.GetKycFileUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ListSupervisionKycFilesUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.OpenKycFileUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.query.ListSupervisionKycFilesQuery;
import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import graphql.GraphQLError;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SpringJUnitConfig(KycGraphQLControllerTest.TestConfig.class)
class KycGraphQLControllerTest {
    private static final UUID FILE_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90");
    private static final UUID MEMBER_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a91");

    @Autowired
    private KycGraphQLController controller;

    @MockitoBean
    private OpenKycFileUseCase openKycFile;

    @MockitoBean
    private ConfirmExtractedFieldsUseCase confirmExtractedFields;

    @MockitoBean
    private DecideBondUseCase decideBond;

    @MockitoBean
    private GetKycFileUseCase getKycFile;

    @MockitoBean
    private GetDocumentDownloadUseCase getDocumentDownload;

    @MockitoBean
    private ListSupervisionKycFilesUseCase listKycFiles;

    @Test
    @WithMockUser(username = "reviewer", authorities = "ROLE_TELLER")
    void tellerCanReadAndActorIdentityIsPassedToApplicationPort() {
        when(getKycFile.get(FILE_ID, "reviewer", "TELLER")).thenReturn(file());

        assertThat(controller.kycFile(FILE_ID).kycFileId()).isEqualTo(FILE_ID);

        verify(getKycFile).get(FILE_ID, "reviewer", "TELLER");
    }

    @Test
    @WithMockUser(username = "reviewer", authorities = "ROLE_TELLER")
    void tellerCannotDecideBond() {
        assertThatThrownBy(
                        () -> controller.decideBond(new DecideBondInput(FILE_ID, "COMMON_EMPLOYER", "CERTIFIED", null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @WithMockUser(username = "board-reviewer", authorities = "ROLE_BOARD")
    void boardCanDecideBondUsingContractResponseType() {
        Instant now = Instant.parse("2026-11-25T15:04:05Z");
        KycFileDto result = new KycFileDto(
                FILE_ID,
                MEMBER_ID,
                "OPEN",
                "AI_ASSISTED",
                "board-reviewer",
                now,
                now,
                2,
                List.of(),
                null,
                new BondOpinionDto("COMMON_EMPLOYER", "v1", List.of(), now, "CERTIFIED", "board-reviewer", now));
        when(decideBond.decide(FILE_ID, "COMMON_EMPLOYER", "CERTIFIED", null, "board-reviewer"))
                .thenReturn(result);

        assertThat(controller
                        .decideBond(new DecideBondInput(FILE_ID, "COMMON_EMPLOYER", "CERTIFIED", null))
                        .proposal())
                .isEqualTo("COMMON_EMPLOYER");

        verify(decideBond).decide(FILE_ID, "COMMON_EMPLOYER", "CERTIFIED", null, "board-reviewer");
    }

    @Test
    @WithMockUser(username = "board-reviewer", authorities = "ROLE_BOARD")
    void appliesFileFiltersInTheApplicationQueryBeforePagination() {
        when(listKycFiles.list(org.mockito.ArgumentMatchers.any(ListSupervisionKycFilesQuery.class)))
                .thenReturn(new KycFileDto.ListPage(List.of(file()), 8, null));

        GraphQLKycFileConnection connection = controller.kycFiles(
                java.util.Map.of("memberId", MEMBER_ID, "status", "OPEN"), java.util.Map.of("first", 1));

        org.mockito.ArgumentCaptor<ListSupervisionKycFilesQuery> query =
                org.mockito.ArgumentCaptor.forClass(ListSupervisionKycFilesQuery.class);
        verify(listKycFiles).list(query.capture());
        assertThat(query.getValue().memberId()).isEqualTo(MEMBER_ID);
        assertThat(query.getValue().status()).isEqualTo("OPEN");
        assertThat(query.getValue().pageSize()).isEqualTo(1);
        assertThat(connection.totalCount()).isEqualTo(8);
        assertThat(connection.pageInfo().hasNextPage()).isTrue();
    }

    @Test
    void errorResolverExposesStableCodeWithoutDomainMessage() {
        GraphQLError error = new KycGraphQlExceptionResolver()
                .resolveToSingleError(new DomainException(ErrorCode.NOT_FOUND, "private member detail"), null);

        assertThat(error.getExtensions()).containsEntry("code", "NOT_FOUND");
        assertThat(error.getMessage()).doesNotContain("private member detail");
    }

    private static KycFileDto file() {
        Instant now = Instant.parse("2026-11-25T15:04:05Z");
        return new KycFileDto(
                FILE_ID, MEMBER_ID, "OPEN", "AI_ASSISTED", "reviewer", now, now, 1, List.of(), null, null);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity
    static class TestConfig {
        @Bean
        KycGraphQLController controller(
                OpenKycFileUseCase open,
                ConfirmExtractedFieldsUseCase confirm,
                DecideBondUseCase decide,
                GetKycFileUseCase get,
                GetDocumentDownloadUseCase download,
                ListSupervisionKycFilesUseCase list) {
            return new KycGraphQLController(open, confirm, decide, get, download, list);
        }
    }
}

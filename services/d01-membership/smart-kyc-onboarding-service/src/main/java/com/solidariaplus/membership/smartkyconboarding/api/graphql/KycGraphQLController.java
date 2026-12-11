package com.solidariaplus.membership.smartkyconboarding.api.graphql;

import com.solidariaplus.membership.smartkyconboarding.api.graphql.input.ConfirmExtractedFieldsInput;
import com.solidariaplus.membership.smartkyconboarding.api.graphql.input.DecideBondInput;
import com.solidariaplus.membership.smartkyconboarding.api.graphql.input.OpenKycFileInput;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ConfirmExtractedFieldsUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.DecideBondUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.GetDocumentDownloadUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.GetKycFileUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.OpenKycFileUseCase;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * GraphQL controller for KYC onboarding. Roles enforced by Spring Security method authorization.
 */
@Controller
public class KycGraphQLController {

    private final OpenKycFileUseCase openKycFileUseCase;
    private final ConfirmExtractedFieldsUseCase confirmExtractedFieldsUseCase;
    private final DecideBondUseCase decideBondUseCase;
    private final GetKycFileUseCase getKycFileUseCase;
    private final GetDocumentDownloadUseCase getDocumentDownloadUseCase;

    public KycGraphQLController(
            OpenKycFileUseCase openKycFileUseCase,
            ConfirmExtractedFieldsUseCase confirmExtractedFieldsUseCase,
            DecideBondUseCase decideBondUseCase,
            GetKycFileUseCase getKycFileUseCase,
            GetDocumentDownloadUseCase getDocumentDownloadUseCase) {
        this.openKycFileUseCase = openKycFileUseCase;
        this.confirmExtractedFieldsUseCase = confirmExtractedFieldsUseCase;
        this.decideBondUseCase = decideBondUseCase;
        this.getKycFileUseCase = getKycFileUseCase;
        this.getDocumentDownloadUseCase = getDocumentDownloadUseCase;
    }

    @QueryMapping
    public GraphQLKycFile kycFile(@Argument UUID kycFileId) {
        return GraphQLKycFile.from(getKycFileUseCase.get(kycFileId, null, null));
    }

    @MutationMapping
    public GraphQLKycFile openKycFile(@Argument OpenKycFileInput input) {
        return GraphQLKycFile.from(openKycFileUseCase.open(input.memberId(), input.extractionMode(), null));
    }

    @MutationMapping
    public GraphQLKycFile confirmExtractedFields(@Argument ConfirmExtractedFieldsInput input) {
        return GraphQLKycFile.from(confirmExtractedFieldsUseCase.confirm(
                input.kycFileId(),
                input.names(),
                input.idNumber(),
                input.birthDate(),
                input.expiryDate(),
                input.checkDigitValid(),
                null));
    }

    @MutationMapping
    public GraphQLKycFile decideBond(@Argument DecideBondInput input) {
        return GraphQLKycFile.from(decideBondUseCase.decide(
                input.kycFileId(), input.bondType(), input.decision(), input.reasonCodes(), null));
    }

    @QueryMapping
    public GraphQLDocumentDownload documentDownload(@Argument UUID documentId) {
        var dto = getDocumentDownloadUseCase.getDownloadUrl(documentId, null, null);
        return new GraphQLDocumentDownload(dto.documentId(), dto.downloadUrl(), dto.expiresAt());
    }
}

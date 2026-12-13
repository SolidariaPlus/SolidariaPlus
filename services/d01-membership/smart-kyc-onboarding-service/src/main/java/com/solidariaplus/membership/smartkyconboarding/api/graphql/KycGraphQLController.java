package com.solidariaplus.membership.smartkyconboarding.api.graphql;

import com.solidariaplus.membership.smartkyconboarding.api.graphql.input.ConfirmExtractedFieldsInput;
import com.solidariaplus.membership.smartkyconboarding.api.graphql.input.DecideBondInput;
import com.solidariaplus.membership.smartkyconboarding.api.graphql.input.OpenKycFileInput;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ConfirmExtractedFieldsUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.DecideBondUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.GetDocumentDownloadUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.GetKycFileUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ListSupervisionKycFilesUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.OpenKycFileUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.query.ListSupervisionKycFilesQuery;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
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
    private final ListSupervisionKycFilesUseCase listKycFilesUseCase;

    public KycGraphQLController(
            OpenKycFileUseCase openKycFileUseCase,
            ConfirmExtractedFieldsUseCase confirmExtractedFieldsUseCase,
            DecideBondUseCase decideBondUseCase,
            GetKycFileUseCase getKycFileUseCase,
            GetDocumentDownloadUseCase getDocumentDownloadUseCase,
            ListSupervisionKycFilesUseCase listKycFilesUseCase) {
        this.openKycFileUseCase = openKycFileUseCase;
        this.confirmExtractedFieldsUseCase = confirmExtractedFieldsUseCase;
        this.decideBondUseCase = decideBondUseCase;
        this.getKycFileUseCase = getKycFileUseCase;
        this.getDocumentDownloadUseCase = getDocumentDownloadUseCase;
        this.listKycFilesUseCase = listKycFilesUseCase;
    }

    @QueryMapping
    @PreAuthorize("hasAnyAuthority('ROLE_TELLER', 'ROLE_BOARD')")
    public GraphQLKycFile kycFile(@Argument UUID kycFileId) {
        return GraphQLKycFile.from(getKycFileUseCase.get(kycFileId, actorSub(), actorRole()));
    }

    @QueryMapping
    @PreAuthorize("hasAnyAuthority('ROLE_TELLER', 'ROLE_BOARD')")
    public GraphQLKycFileConnection kycFiles(
            @Argument Map<String, Object> filter, @Argument Map<String, Object> pagination) {
        int first = number(pagination, "first", 20);
        int last = number(pagination, "last", 0);
        if (first < 1 || first > 100 || last < 0 || last > 100 || (last > 0 && first != 20)) {
            throw new IllegalArgumentException("Invalid pagination");
        }
        String after = text(pagination, "after");
        String before = text(pagination, "before");
        int offset = after != null ? decodeCursor(after) + 1 : before != null ? decodeCursor(before) : 0;
        int pageSize = last > 0 ? last : first;
        if (last > 0 && before != null) {
            offset = Math.max(0, offset - last);
        }
        int page = offset / pageSize;
        int withinPage = offset % pageSize;
        var result = listKycFilesUseCase.list(new ListSupervisionKycFilesQuery(
                actorSub(), null, memberId(filter), text(filter, "status"), null, null, page, pageSize + withinPage));
        int startOffset = offset;
        List<GraphQLKycFile> files = result.content().stream()
                .map(GraphQLKycFile::from)
                .skip(withinPage)
                .limit(pageSize)
                .toList();
        int count = result.totalCount();
        List<GraphQLKycFileConnection.Edge> edges = java.util.stream.IntStream.range(0, files.size())
                .mapToObj(
                        index -> new GraphQLKycFileConnection.Edge(files.get(index), encodeCursor(startOffset + index)))
                .toList();
        String start = edges.isEmpty() ? null : edges.getFirst().cursor();
        String end = edges.isEmpty() ? null : edges.getLast().cursor();
        return new GraphQLKycFileConnection(
                edges,
                new GraphQLKycFileConnection.PageInfo(offset + files.size() < count, offset > 0, start, end),
                count);
    }

    @MutationMapping
    @PreAuthorize("hasAuthority('ROLE_TELLER')")
    public GraphQLKycFile openKycFile(@Argument OpenKycFileInput input) {
        return GraphQLKycFile.from(openKycFileUseCase.open(input.memberId(), input.extractionMode(), actorSub()));
    }

    @MutationMapping
    @PreAuthorize("hasAuthority('ROLE_TELLER')")
    public GraphQLConfirmedIdentity confirmExtractedFields(@Argument ConfirmExtractedFieldsInput input) {
        return GraphQLConfirmedIdentity.from(confirmExtractedFieldsUseCase
                .confirm(
                        input.kycFileId(),
                        input.names(),
                        input.idNumber(),
                        input.birthDate(),
                        input.expiryDate(),
                        input.checkDigitValid(),
                        actorSub())
                .identity());
    }

    @MutationMapping
    @PreAuthorize("hasAuthority('ROLE_BOARD')")
    public GraphQLBondOpinion decideBond(@Argument DecideBondInput input) {
        return GraphQLBondOpinion.from(decideBondUseCase
                .decide(input.kycFileId(), input.bondType(), input.decision(), input.reasonCodes(), actorSub())
                .opinion());
    }

    @QueryMapping
    @PreAuthorize("hasAnyAuthority('ROLE_TELLER', 'ROLE_BOARD')")
    public GraphQLDocumentDownload documentDownload(@Argument UUID documentId) {
        var dto = getDocumentDownloadUseCase.getDownloadUrl(documentId, actorSub(), actorRole());
        return new GraphQLDocumentDownload(dto.documentId(), dto.downloadUrl(), dto.expiresAt());
    }

    private static String actorSub() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : authentication.getName();
    }

    private static String actorRole() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return null;
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.equals("ROLE_TELLER") || authority.equals("ROLE_BOARD"))
                .map(authority -> authority.substring("ROLE_".length()))
                .findFirst()
                .orElse(null);
    }

    private static UUID memberId(Map<String, Object> filter) {
        if (filter == null) {
            return null;
        }
        Object value = filter.get("memberId");
        if (value == null) {
            return null;
        }
        try {
            UUID memberId = value instanceof UUID uuid ? uuid : UUID.fromString(value.toString());
            if (memberId.version() != 7 || !memberId.toString().equalsIgnoreCase(value.toString())) {
                throw new IllegalArgumentException("Invalid member ID filter");
            }
            return memberId;
        } catch (IllegalArgumentException invalidMemberId) {
            throw new IllegalArgumentException("Invalid member ID filter");
        }
    }

    private static int number(Map<String, Object> values, String name, int fallback) {
        Object value = values == null ? null : values.get(name);
        return value instanceof Number number ? number.intValue() : fallback;
    }

    private static String text(Map<String, Object> values, String name) {
        Object value = values == null ? null : values.get(name);
        return value instanceof String text ? text : null;
    }

    private static int decodeCursor(String cursor) {
        try {
            int offset = Integer.parseInt(new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8));
            if (offset < 0) {
                throw new IllegalArgumentException("Invalid pagination cursor");
            }
            return offset;
        } catch (IllegalArgumentException invalidCursor) {
            throw new IllegalArgumentException("Invalid pagination cursor");
        }
    }

    private static String encodeCursor(int offset) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(Integer.toString(offset).getBytes(StandardCharsets.UTF_8));
    }
}

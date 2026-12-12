package com.solidariaplus.membership.membermanagement.api.graphql;

import com.solidariaplus.membership.membermanagement.api.dto.MemberFilter;
import com.solidariaplus.membership.membermanagement.api.dto.PaginationInput;
import com.solidariaplus.membership.membermanagement.api.graphql.Views.CertificateDownload;
import com.solidariaplus.membership.membermanagement.api.graphql.Views.EligibilityView;
import com.solidariaplus.membership.membermanagement.api.graphql.Views.MemberConnection;
import com.solidariaplus.membership.membermanagement.api.graphql.Views.MemberEdge;
import com.solidariaplus.membership.membermanagement.api.graphql.Views.MemberView;
import com.solidariaplus.membership.membermanagement.api.graphql.Views.PageInfo;
import com.solidariaplus.membership.membermanagement.application.query.MemberQueryService;
import com.solidariaplus.membership.membermanagement.application.service.CertificateDownloadService;
import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.model.CertificateLink;
import com.solidariaplus.membership.membermanagement.domain.model.MemberPage;
import com.solidariaplus.membership.membermanagement.domain.model.MemberSearch;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

@Controller
public class MemberQueryController {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("America/Guayaquil");
    private static final int DEFAULT_PAGE = 20;
    private static final int MAX_PAGE = 100;

    private final MemberQueryService queries;
    private final CertificateDownloadService certificates;

    public MemberQueryController(MemberQueryService queries, CertificateDownloadService certificates) {
        this.queries = queries;
        this.certificates = certificates;
    }

    @QueryMapping
    @PreAuthorize(Permissions.MEMBER)
    public MemberView me(@AuthenticationPrincipal Jwt token) {
        return MemberView.of(queries.member(Permissions.memberIdOf(token)));
    }

    @QueryMapping
    @PreAuthorize(Permissions.TELLER_BOARD_OR_OWNER)
    public EligibilityView eligibility(@Argument UUID memberId) {
        return EligibilityView.of(queries.eligibility(memberId));
    }

    @QueryMapping
    @PreAuthorize(Permissions.TELLER_OR_BOARD)
    public MemberView member(@Argument UUID memberId) {
        return MemberView.of(queries.member(memberId));
    }

    @QueryMapping
    @PreAuthorize(Permissions.TELLER_OR_BOARD)
    public MemberConnection members(@Argument MemberFilter filter, @Argument PaginationInput pagination) {
        MemberPage page = queries.search(search(filter, pagination));
        List<MemberEdge> edges = page.members().stream()
                .map(member -> new MemberEdge(MemberView.of(member), Cursors.encode(member.memberNumber())))
                .toList();
        PageInfo pageInfo = new PageInfo(
                page.hasNext(),
                page.hasPrevious(),
                edges.isEmpty() ? null : edges.getFirst().cursor(),
                edges.isEmpty() ? null : edges.getLast().cursor());
        return new MemberConnection(edges, pageInfo, Math.toIntExact(page.totalCount()));
    }

    @QueryMapping
    @PreAuthorize(Permissions.TELLER_BOARD_OR_OWNER)
    public CertificateDownload certificateDownload(@Argument UUID memberId, Principal caller) {
        CertificateLink link = certificates.download(memberId, Permissions.actorOf((Authentication) caller));
        return new CertificateDownload(link.downloadUrl(), Views.utc(link.expiresAt()));
    }

    /** {@code last} or {@code before} page backwards; {@code first} has a schema default of 20. */
    private static MemberSearch search(MemberFilter filter, PaginationInput pagination) {
        MemberFilter by = filter != null ? filter : new MemberFilter(null, null, null, null, null);
        PaginationInput page = pagination != null ? pagination : new PaginationInput(null, null, null, null);
        boolean backward = page.last() != null || page.before() != null;
        Integer requested = page.last() != null ? page.last() : page.first();
        int size = requested != null ? requested : DEFAULT_PAGE;
        if (size < 1 || size > MAX_PAGE) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED);
        }
        return new MemberSearch(
                by.status(),
                by.bondType(),
                by.memberNumber(),
                startOf(by.registeredFrom()),
                startOf(by.registeredTo() != null ? by.registeredTo().plusDays(1) : null),
                Cursors.decode(page.after()),
                Cursors.decode(page.before()),
                size,
                backward);
    }

    private static Instant startOf(LocalDate date) {
        return date != null ? date.atStartOfDay(BUSINESS_ZONE).toInstant() : null;
    }
}

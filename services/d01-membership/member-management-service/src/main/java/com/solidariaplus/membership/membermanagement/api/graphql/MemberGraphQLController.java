package com.solidariaplus.membership.membermanagement.api.graphql;

import com.solidariaplus.membership.membermanagement.api.dto.MemberFilter;
import com.solidariaplus.membership.membermanagement.api.dto.PaginationInput;
import com.solidariaplus.membership.membermanagement.application.query.EligibilityQueryService;
import com.solidariaplus.membership.membermanagement.application.query.MemberQueryService;
import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.MemberNumber;
import com.solidariaplus.membership.membermanagement.infrastructure.observability.MemberManagementMetrics;
import java.util.List;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

@Controller
public class MemberGraphQLController {

    private final MemberQueryService memberQueryService;
    private final EligibilityQueryService eligibilityQueryService;
    private final MemberManagementMetrics metrics;

    public MemberGraphQLController(
            MemberQueryService memberQueryService,
            EligibilityQueryService eligibilityQueryService,
            MemberManagementMetrics metrics) {
        this.memberQueryService = memberQueryService;
        this.eligibilityQueryService = eligibilityQueryService;
        this.metrics = metrics;
    }

    @QueryMapping
    public Member me() {
        // In real implementation, memberId comes from authentication context
        UUID currentMemberId = UUID.fromString("current-member-id"); // Placeholder
        return memberQueryService
                .findById(MemberId.fromString(currentMemberId.toString()))
                .orElseThrow(() -> new IllegalArgumentException("Member not found"));
    }

    @QueryMapping
    public Eligibility eligibility(@Argument String memberId) {
        return eligibilityQueryService
                .getEligibility(MemberId.fromString(memberId))
                .orElseThrow(() -> new IllegalArgumentException("Eligibility not found"));
    }

    @QueryMapping
    public Member member(@Argument String memberId) {
        return memberQueryService
                .findById(MemberId.fromString(memberId))
                .orElseThrow(() -> new IllegalArgumentException("Member not found"));
    }

    @QueryMapping
    public MemberConnection members(@Argument MemberFilter filter, @Argument PaginationInput pagination) {
        List<Member> members = memberQueryService.findAll(
                filter.getStatus(),
                filter.getBondType(),
                filter.getMemberNumber() != null ? MemberNumber.of(filter.getMemberNumber()) : null,
                filter.getRegisteredFrom(),
                filter.getRegisteredTo(),
                pagination.getFirst(),
                0 // offset - simplified
                );

        long totalCount = memberQueryService.count(
                filter.getStatus(),
                filter.getBondType(),
                filter.getMemberNumber() != null ? MemberNumber.of(filter.getMemberNumber()) : null,
                filter.getRegisteredFrom(),
                filter.getRegisteredTo());

        return new MemberConnection(members, totalCount);
    }

    @QueryMapping
    public CertificateDownload certificateDownload(@Argument String memberId) {
        metrics.recordCertificateGenerationFailure();
        throw new IllegalStateException("Certificate generation is not configured");
    }

    public record MemberConnection(List<Member> edges, long totalCount) {}

    public record CertificateDownload(String downloadUrl, java.time.Instant expiresAt) {}
}

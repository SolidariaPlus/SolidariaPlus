package com.solidariaplus.membership.membermanagement.api.graphql;

import com.solidariaplus.membership.membermanagement.domain.model.AssemblyMinutes;
import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.EndType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import com.solidariaplus.membership.membermanagement.domain.model.Settlement;
import com.solidariaplus.membership.membermanagement.domain.model.SettlementStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/** Object types of contracts/graphql/member-management.graphql; none of them carries personal data. */
final class Views {
    private Views() {}

    static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    record MemberView(
            UUID memberId,
            String memberNumber,
            BondType bondType,
            MemberStatus status,
            LocalDate admissionDate,
            Integer certificateNumber,
            OffsetDateTime registeredAt,
            EligibilityView eligibility) {

        static MemberView of(Member member) {
            return new MemberView(
                    member.memberId(),
                    member.memberNumber(),
                    member.bondType(),
                    member.status(),
                    member.admissionDate(),
                    member.certificateNumber(),
                    utc(member.registeredAt()),
                    EligibilityView.of(member.eligibility()));
        }
    }

    record EligibilityView(
            int version,
            boolean canTransact,
            boolean canApplyForCredit,
            boolean canVote,
            List<Restriction> restrictions,
            OffsetDateTime effectiveAt) {

        static EligibilityView of(Eligibility eligibility) {
            return new EligibilityView(
                    eligibility.version(),
                    eligibility.canTransact(),
                    eligibility.canApplyForCredit(),
                    eligibility.canVote(),
                    eligibility.restrictions(),
                    utc(eligibility.effectiveAt()));
        }
    }

    record RegisteredCandidate(UUID memberId, String memberNumber, BondType bondType, OffsetDateTime registeredAt) {}

    record AdmittedMember(
            UUID memberId,
            String memberNumber,
            int certificateNumber,
            LocalDate admissionDate,
            OffsetDateTime admittedAt) {}

    record SuspendedMember(UUID memberId, OffsetDateTime suspendedAt) {}

    record MembershipEndedResult(
            UUID memberId, EndType endType, AssemblyMinutes assemblyMinutes, OffsetDateTime endedAt) {}

    record MemberConnection(List<MemberEdge> edges, PageInfo pageInfo, int totalCount) {}

    record MemberEdge(MemberView node, String cursor) {}

    record PageInfo(boolean hasNextPage, boolean hasPreviousPage, String startCursor, String endCursor) {}

    record CertificateDownload(String downloadUrl, OffsetDateTime expiresAt) {}

    record SettlementView(
            UUID settlementId,
            UUID memberId,
            long positionCents,
            long obligationsCents,
            long netCents,
            SettlementStatus status,
            OffsetDateTime requestedAt,
            OffsetDateTime authorizedAt) {

        static SettlementView of(Settlement settlement) {
            return new SettlementView(
                    settlement.settlementId(),
                    settlement.memberId(),
                    settlement.positionCents(),
                    settlement.obligationsCents(),
                    settlement.netCents(),
                    settlement.status(),
                    utc(settlement.requestedAt()),
                    settlement.authorizedAt() == null ? null : utc(settlement.authorizedAt()));
        }
    }

    record RestrictedListUpload(String presignedUrl, UUID listId, OffsetDateTime expiresAt) {}
}

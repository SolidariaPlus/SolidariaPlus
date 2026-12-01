package com.solidariaplus.membership.membermanagement.domain.model;

import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import java.time.Instant;
import java.util.UUID;

/**
 * Withdrawal settlement with dual control: the net is the position minus the obligations, which may
 * not exceed it (RN-01-09), and a different person authorizes it (RF-01-15).
 */
public record Settlement(
        UUID settlementId,
        UUID memberId,
        long positionCents,
        long obligationsCents,
        UUID requestedBySub,
        Instant requestedAt,
        UUID authorizedBySub,
        Instant authorizedAt,
        SettlementStatus status) {

    public static Settlement request(
            UUID memberId, long positionCents, long obligationsCents, UUID requestedBySub, Instant at) {
        if (positionCents < 0 || obligationsCents < 0) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED);
        }
        if (obligationsCents > positionCents) {
            throw new DomainException(ErrorCode.SETTLEMENT_OBLIGATIONS_EXCEED_POSITION);
        }
        return new Settlement(
                Uuids.v7(),
                memberId,
                positionCents,
                obligationsCents,
                requestedBySub,
                at,
                null,
                null,
                SettlementStatus.PENDING_AUTHORIZATION);
    }

    /** Authorizing completes the withdrawal: there is no payment step in this service. */
    public Settlement authorize(UUID authorizer, Instant at) {
        if (status != SettlementStatus.PENDING_AUTHORIZATION) {
            throw new DomainException(ErrorCode.MEMBER_NOT_ELIGIBLE);
        }
        if (requestedBySub.equals(authorizer)) {
            throw new DomainException(ErrorCode.SAME_PERSON_NOT_ALLOWED);
        }
        return new Settlement(
                settlementId,
                memberId,
                positionCents,
                obligationsCents,
                requestedBySub,
                requestedAt,
                authorizer,
                at,
                SettlementStatus.COMPLETED);
    }

    public long netCents() {
        return positionCents - obligationsCents;
    }
}

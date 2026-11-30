package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class Settlement {
    private final UUID settlementId;
    private final MemberId memberId;
    private final long positionCents;
    private final long obligationsCents;
    private final long netCents;
    private final UUID requestedBySub;
    private UUID authorizedBySub;
    private final Instant requestedAt;
    private Instant authorizedAt;
    private SettlementStatus status;

    public Settlement(
            UUID settlementId,
            MemberId memberId,
            long positionCents,
            long obligationsCents,
            long netCents,
            UUID requestedBySub,
            Instant requestedAt) {
        this.settlementId = Objects.requireNonNull(settlementId);
        this.memberId = Objects.requireNonNull(memberId);
        this.positionCents = positionCents;
        this.obligationsCents = obligationsCents;
        this.netCents = netCents;
        this.requestedBySub = Objects.requireNonNull(requestedBySub);
        this.requestedAt = Objects.requireNonNull(requestedAt);
        this.status = SettlementStatus.PENDING_AUTHORIZATION;

        if (obligationsCents > positionCents) {
            throw new IllegalArgumentException("Settlement obligations exceed position");
        }
    }

    public void authorize(UUID authorizedBySub, Instant authorizedAt) {
        if (this.authorizedBySub != null) {
            throw new IllegalStateException("Settlement already authorized");
        }
        if (this.requestedBySub.equals(authorizedBySub)) {
            throw new IllegalArgumentException("Same person cannot request and authorize settlement");
        }
        this.authorizedBySub = Objects.requireNonNull(authorizedBySub);
        this.authorizedAt = Objects.requireNonNull(authorizedAt);
        this.status = SettlementStatus.AUTHORIZED;
    }

    public UUID getSettlementId() {
        return settlementId;
    }

    public MemberId getMemberId() {
        return memberId;
    }

    public long getPositionCents() {
        return positionCents;
    }

    public long getObligationsCents() {
        return obligationsCents;
    }

    public long getNetCents() {
        return netCents;
    }

    public UUID getRequestedBySub() {
        return requestedBySub;
    }

    public UUID getAuthorizedBySub() {
        return authorizedBySub;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public Instant getAuthorizedAt() {
        return authorizedAt;
    }

    public SettlementStatus getStatus() {
        return status;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Settlement settlement = (Settlement) o;
        return Objects.equals(settlementId, settlement.settlementId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(settlementId);
    }
}

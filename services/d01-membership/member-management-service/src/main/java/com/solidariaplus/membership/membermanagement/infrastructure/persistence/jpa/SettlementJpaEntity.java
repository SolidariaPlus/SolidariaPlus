package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "settlements")
public class SettlementJpaEntity {
    @Id
    @Column(name = "settlement_id", nullable = false)
    private UUID settlementId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private MemberJpaEntity member;

    @Column(name = "position_cents", nullable = false)
    private long positionCents;

    @Column(name = "obligations_cents", nullable = false)
    private long obligationsCents;

    @Column(name = "net_cents", nullable = false)
    private long netCents;

    @Column(name = "requested_by_sub", nullable = false)
    private UUID requestedBySub;

    @Column(name = "authorized_by_sub")
    private UUID authorizedBySub;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    @Column(name = "authorized_at")
    private Instant authorizedAt;

    @Column(name = "status", nullable = false, length = 30)
    private String status;

    public UUID getSettlementId() {
        return settlementId;
    }

    public void setSettlementId(UUID settlementId) {
        this.settlementId = settlementId;
    }

    public MemberJpaEntity getMember() {
        return member;
    }

    public void setMember(MemberJpaEntity member) {
        this.member = member;
    }

    public long getPositionCents() {
        return positionCents;
    }

    public void setPositionCents(long positionCents) {
        this.positionCents = positionCents;
    }

    public long getObligationsCents() {
        return obligationsCents;
    }

    public void setObligationsCents(long obligationsCents) {
        this.obligationsCents = obligationsCents;
    }

    public long getNetCents() {
        return netCents;
    }

    public void setNetCents(long netCents) {
        this.netCents = netCents;
    }

    public UUID getRequestedBySub() {
        return requestedBySub;
    }

    public void setRequestedBySub(UUID requestedBySub) {
        this.requestedBySub = requestedBySub;
    }

    public UUID getAuthorizedBySub() {
        return authorizedBySub;
    }

    public void setAuthorizedBySub(UUID authorizedBySub) {
        this.authorizedBySub = authorizedBySub;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public void setRequestedAt(Instant requestedAt) {
        this.requestedAt = requestedAt;
    }

    public Instant getAuthorizedAt() {
        return authorizedAt;
    }

    public void setAuthorizedAt(Instant authorizedAt) {
        this.authorizedAt = authorizedAt;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}

package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "member_status_changes")
public class MemberStatusChangeJpaEntity {
    @Id
    @Column(name = "change_number", nullable = false)
    private Long changeNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private MemberJpaEntity member;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt;

    public Long getChangeNumber() {
        return changeNumber;
    }

    public void setChangeNumber(Long changeNumber) {
        this.changeNumber = changeNumber;
    }

    public MemberJpaEntity getMember() {
        return member;
    }

    public void setMember(MemberJpaEntity member) {
        this.member = member;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public Instant getChangedAt() {
        return changedAt;
    }

    public void setChangedAt(Instant changedAt) {
        this.changedAt = changedAt;
    }
}

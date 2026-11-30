package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "eligibility")
public class EligibilityJpaEntity {
    @Id
    @Column(name = "member_id", nullable = false)
    private UUID memberId;

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "member_id")
    private MemberJpaEntity member;

    @Column(name = "version", nullable = false)
    private int version;

    @Column(name = "can_transact", nullable = false)
    private boolean canTransact;

    @Column(name = "can_apply_for_credit", nullable = false)
    private boolean canApplyForCredit;

    @Column(name = "can_vote", nullable = false)
    private boolean canVote;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "eligibility_restrictions", joinColumns = @JoinColumn(name = "member_id"))
    @Column(name = "restriction", nullable = false, length = 30)
    private java.util.List<String> restrictions;

    @Column(name = "effective_at", nullable = false)
    private Instant effectiveAt;

    public UUID getMemberId() {
        return memberId;
    }

    public void setMemberId(UUID memberId) {
        this.memberId = memberId;
    }

    public MemberJpaEntity getMember() {
        return member;
    }

    public void setMember(MemberJpaEntity member) {
        this.member = member;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public boolean isCanTransact() {
        return canTransact;
    }

    public void setCanTransact(boolean canTransact) {
        this.canTransact = canTransact;
    }

    public boolean isCanApplyForCredit() {
        return canApplyForCredit;
    }

    public void setCanApplyForCredit(boolean canApplyForCredit) {
        this.canApplyForCredit = canApplyForCredit;
    }

    public boolean isCanVote() {
        return canVote;
    }

    public void setCanVote(boolean canVote) {
        this.canVote = canVote;
    }

    public java.util.List<String> getRestrictions() {
        return restrictions;
    }

    public void setRestrictions(java.util.List<String> restrictions) {
        this.restrictions = restrictions;
    }

    public Instant getEffectiveAt() {
        return effectiveAt;
    }

    public void setEffectiveAt(Instant effectiveAt) {
        this.effectiveAt = effectiveAt;
    }
}

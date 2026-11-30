package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "screening_matches",
        uniqueConstraints = {
            @UniqueConstraint(
                    name = "uq_list_member_entry",
                    columnNames = {"list_id", "member_id", "list_entry_ref"})
        })
public class ScreeningMatchJpaEntity {
    @Id
    @Column(name = "match_id", nullable = false)
    private UUID matchId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "list_id", nullable = false)
    private RestrictedListJpaEntity restrictedList;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private MemberJpaEntity member;

    @Column(name = "screening_run_id", nullable = false)
    private UUID screeningRunId;

    @Column(name = "list_entry_ref", nullable = false, length = 255)
    private String listEntryRef;

    @Column(name = "match_type", nullable = false, length = 30)
    private String matchType;

    @Column(name = "score", nullable = false)
    private double score;

    @Column(name = "detected_at", nullable = false)
    private Instant detectedAt;

    public UUID getMatchId() {
        return matchId;
    }

    public void setMatchId(UUID matchId) {
        this.matchId = matchId;
    }

    public RestrictedListJpaEntity getRestrictedList() {
        return restrictedList;
    }

    public void setRestrictedList(RestrictedListJpaEntity restrictedList) {
        this.restrictedList = restrictedList;
    }

    public MemberJpaEntity getMember() {
        return member;
    }

    public void setMember(MemberJpaEntity member) {
        this.member = member;
    }

    public UUID getScreeningRunId() {
        return screeningRunId;
    }

    public void setScreeningRunId(UUID screeningRunId) {
        this.screeningRunId = screeningRunId;
    }

    public String getListEntryRef() {
        return listEntryRef;
    }

    public void setListEntryRef(String listEntryRef) {
        this.listEntryRef = listEntryRef;
    }

    public String getMatchType() {
        return matchType;
    }

    public void setMatchType(String matchType) {
        this.matchType = matchType;
    }

    public double getScore() {
        return score;
    }

    public void setScore(double score) {
        this.score = score;
    }

    public Instant getDetectedAt() {
        return detectedAt;
    }

    public void setDetectedAt(Instant detectedAt) {
        this.detectedAt = detectedAt;
    }
}

package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class ScreeningMatch {
    private final UUID matchId;
    private final UUID listId;
    private final MemberId memberId;
    private final UUID screeningRunId;
    private final String listEntryRef;
    private final MatchType matchType;
    private final double score;
    private final Instant detectedAt;

    public ScreeningMatch(
            UUID matchId,
            UUID listId,
            MemberId memberId,
            UUID screeningRunId,
            String listEntryRef,
            MatchType matchType,
            double score,
            Instant detectedAt) {
        this.matchId = Objects.requireNonNull(matchId);
        this.listId = Objects.requireNonNull(listId);
        this.memberId = Objects.requireNonNull(memberId);
        this.screeningRunId = Objects.requireNonNull(screeningRunId);
        this.listEntryRef = Objects.requireNonNull(listEntryRef);
        this.matchType = Objects.requireNonNull(matchType);
        this.score = score;
        this.detectedAt = Objects.requireNonNull(detectedAt);

        if (score < 0.0 || score > 1.0) {
            throw new IllegalArgumentException("Score must be between 0.0 and 1.0");
        }
    }

    public UUID getMatchId() {
        return matchId;
    }

    public UUID getListId() {
        return listId;
    }

    public MemberId getMemberId() {
        return memberId;
    }

    public UUID getScreeningRunId() {
        return screeningRunId;
    }

    public String getListEntryRef() {
        return listEntryRef;
    }

    public MatchType getMatchType() {
        return matchType;
    }

    public double getScore() {
        return score;
    }

    public Instant getDetectedAt() {
        return detectedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        ScreeningMatch that = (ScreeningMatch) o;
        return Objects.equals(matchId, that.matchId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(matchId);
    }
}

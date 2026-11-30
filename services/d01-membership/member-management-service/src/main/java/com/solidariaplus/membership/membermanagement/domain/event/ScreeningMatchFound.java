package com.solidariaplus.membership.membermanagement.domain.event;

import com.solidariaplus.membership.membermanagement.domain.model.MatchType;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class ScreeningMatchFound {
    private final UUID eventId;
    private final MemberId memberId;
    private final UUID screeningRunId;
    private final UUID listId;
    private final String listEntryRef;
    private final MatchType matchType;
    private final double score;
    private final Instant detectedAt;
    private final Instant occurredAt;

    public ScreeningMatchFound(
            MemberId memberId,
            UUID screeningRunId,
            UUID listId,
            String listEntryRef,
            MatchType matchType,
            double score,
            Instant detectedAt) {
        this.eventId = UUID.randomUUID();
        this.memberId = Objects.requireNonNull(memberId);
        this.screeningRunId = Objects.requireNonNull(screeningRunId);
        this.listId = Objects.requireNonNull(listId);
        this.listEntryRef = Objects.requireNonNull(listEntryRef);
        this.matchType = Objects.requireNonNull(matchType);
        this.score = score;
        this.detectedAt = Objects.requireNonNull(detectedAt);
        this.occurredAt = Instant.now();

        if (score < 0.0 || score > 1.0) {
            throw new IllegalArgumentException("Score must be between 0.0 and 1.0");
        }
    }

    public UUID getEventId() {
        return eventId;
    }

    public MemberId getMemberId() {
        return memberId;
    }

    public UUID getScreeningRunId() {
        return screeningRunId;
    }

    public UUID getListId() {
        return listId;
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

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getEventType() {
        return "ec.solidariaplus.membership.ScreeningMatchFound.v1";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        ScreeningMatchFound that = (ScreeningMatchFound) o;
        return Objects.equals(eventId, that.eventId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId);
    }
}

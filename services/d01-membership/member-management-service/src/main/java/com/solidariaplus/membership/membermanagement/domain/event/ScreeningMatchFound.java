package com.solidariaplus.membership.membermanagement.domain.event;

import com.solidariaplus.membership.membermanagement.domain.model.MatchType;
import java.time.Instant;
import java.util.UUID;

/** Reported to MS-14 on the restricted topic: identifiers and score only (ADR-081). */
public record ScreeningMatchFound(
        UUID memberId,
        UUID screeningRunId,
        UUID listId,
        String listEntryRef,
        MatchType matchType,
        double score,
        Instant detectedAt)
        implements DomainEvent {

    @Override
    public String key() {
        return memberId.toString();
    }

    @Override
    public String topic() {
        return "member-management.screening";
    }
}

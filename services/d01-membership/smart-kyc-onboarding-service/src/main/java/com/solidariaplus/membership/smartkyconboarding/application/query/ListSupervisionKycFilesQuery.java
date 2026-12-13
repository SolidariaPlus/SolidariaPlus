package com.solidariaplus.membership.smartkyconboarding.application.query;

import java.time.Instant;
import java.util.UUID;

public record ListSupervisionKycFilesQuery(
        String supervision,
        String grantId,
        UUID memberId,
        String status,
        Instant fromInclusive,
        Instant toExclusive,
        int page,
        int pageSize) {
    public ListSupervisionKycFilesQuery(
            String supervision, Instant fromInclusive, Instant toExclusive, int page, int pageSize) {
        this(supervision, null, null, null, fromInclusive, toExclusive, page, pageSize);
    }
}

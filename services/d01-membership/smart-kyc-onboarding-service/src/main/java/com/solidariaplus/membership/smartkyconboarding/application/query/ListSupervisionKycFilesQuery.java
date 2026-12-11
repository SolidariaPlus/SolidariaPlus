package com.solidariaplus.membership.smartkyconboarding.application.query;

import java.time.Instant;

public record ListSupervisionKycFilesQuery(
        String supervision, Instant fromInclusive, Instant toExclusive, int page, int pageSize) {}

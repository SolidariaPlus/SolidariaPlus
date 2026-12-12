package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;

public record MemberStatusChange(MemberStatus status, String reason, Instant changedAt) {}

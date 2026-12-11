package com.solidaria.savings.domain.command;

import java.time.Instant;

/**
 * Command to release a hold from an account.
 */
public record ReleaseHoldCommand(
        String accountId, String memberId, String holdId, String idempotencyKey, Instant releasedAt) {}

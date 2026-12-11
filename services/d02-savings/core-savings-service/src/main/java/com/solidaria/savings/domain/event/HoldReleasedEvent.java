package com.solidaria.savings.domain.event;

import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;

/**
 * Event emitted when a hold is released from an account.
 */
public record HoldReleasedEvent(String accountId, String memberId, String holdId, MoneyCents amount, Instant releasedAt)
        implements DomainEvent {}

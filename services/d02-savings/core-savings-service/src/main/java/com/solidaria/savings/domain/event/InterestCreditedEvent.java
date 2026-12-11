package com.solidaria.savings.domain.event;

import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;

/**
 * Event emitted when interest is credited to an account.
 */
public record InterestCreditedEvent(
        String accountId, String memberId, MoneyCents interestAmount, String currencyCode, Instant creditedAt)
        implements DomainEvent {}

package com.solidaria.savings.domain.event;

import com.solidaria.savings.domain.AccountStatus;
import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;

/**
 * Event emitted when a savings account is opened.
 */
public record AccountOpenedEvent(
        String accountId,

        String memberId,

        MoneyCents openingBalance,

        String currencyCode,

        Instant openedAt,

        AccountStatus status)
        implements DomainEvent {}

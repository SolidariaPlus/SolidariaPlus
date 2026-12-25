package com.solidariaplus.savings.interestandcontributions.domain.event;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Facts that MS-04 publishes on interest-and-contributions.events. */
public sealed interface DomainEvent {

    /** Name of the event in the AsyncAPI contract. */
    default String name() {
        return getClass().getSimpleName();
    }

    /** Partition key. */
    String key();

    record DailyAccrualSummary(
            LocalDate businessDate,
            UUID runId,
            String productCode,
            long accruedCents,
            int accountsCount,
            String rateVersion)
            implements DomainEvent {
        @Override
        public String key() {
            return businessDate.toString();
        }
    }

    record MemberInArrears(UUID memberId, int overdueDuesCount, long overdueAmountCents, LocalDate since, Instant at)
            implements DomainEvent {
        @Override
        public String key() {
            return memberId.toString();
        }
    }

    record ArrearsCleared(UUID memberId, Instant clearedAt) implements DomainEvent {
        @Override
        public String key() {
            return memberId.toString();
        }
    }

    record PaymentReversalCompleted(
            UUID reversalId,
            UUID transactionId,
            UUID paymentId,
            boolean completed,
            String errorCode,
            Instant completedAt)
            implements DomainEvent {
        @Override
        public String key() {
            return reversalId.toString();
        }
    }
}

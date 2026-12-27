package com.solidariaplus.tellertreasury.tellertransactions.domain.event;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.CompensationStep;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionItem;
import java.time.Instant;
import java.time.LocalDate;

/** Facts that MS-08 publishes on teller-transactions.events. */
public sealed interface DomainEvent {

    /** Name of the event in the AsyncAPI contract. */
    default String name() {
        return getClass().getSimpleName();
    }

    /** Partition key. */
    String key();

    record CashTransactionRecorded(Transaction transaction) implements DomainEvent {
        @Override
        public String key() {
            return transaction.origin().memberId().value().toString();
        }
    }

    record ContributionPaymentReceived(
            TransactionId transactionId,
            MemberId memberId,
            TransactionItem item,
            LocalDate businessDate,
            Instant occurredAt)
            implements DomainEvent {
        @Override
        public String key() {
            return memberId.value().toString();
        }
    }

    record ContributionPaymentReversed(
            ReversalId reversalId,
            TransactionId transactionId,
            MemberId memberId,
            TransactionItem item,
            Instant occurredAt)
            implements DomainEvent {
        @Override
        public String key() {
            return memberId.value().toString();
        }
    }

    record LoanPaymentReceived(
            TransactionId transactionId,
            MemberId memberId,
            TransactionItem item,
            LocalDate businessDate,
            Instant occurredAt)
            implements DomainEvent {
        @Override
        public String key() {
            return memberId.value().toString();
        }
    }

    record LoanPaymentReversed(
            ReversalId reversalId,
            TransactionId transactionId,
            MemberId memberId,
            TransactionItem item,
            Instant occurredAt)
            implements DomainEvent {
        @Override
        public String key() {
            return memberId.value().toString();
        }
    }

    record ReversalCompleted(
            ReversalId reversalId, TransactionId transactionId, Subject requestedBy, Instant completedAt)
            implements DomainEvent {
        @Override
        public String key() {
            return transactionId.value().toString();
        }
    }

    record ReversalFailed(
            ReversalId reversalId,
            TransactionId transactionId,
            CompensationStep failedStep,
            String errorCode,
            Subject requestedBy,
            Instant failedAt)
            implements DomainEvent {
        @Override
        public String key() {
            return transactionId.value().toString();
        }
    }

    record AuthorizationRequested(Reversal reversal, Subject requestedBy, long amountCents) implements DomainEvent {
        @Override
        public String key() {
            return reversal.id().value().toString();
        }
    }
}

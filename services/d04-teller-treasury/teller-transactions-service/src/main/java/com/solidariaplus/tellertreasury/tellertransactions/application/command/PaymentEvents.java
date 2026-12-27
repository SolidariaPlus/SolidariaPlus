package com.solidariaplus.tellertreasury.tellertransactions.application.command;

import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.event.DomainEvent;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Ledger;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

final class PaymentEvents {

    private PaymentEvents() {}

    static List<DomainEvent> received(Transaction transaction) {
        List<DomainEvent> events = new ArrayList<>();
        events.add(new DomainEvent.CashTransactionRecorded(transaction));
        Instant at = transaction.completedAt().orElseThrow();
        transaction.items().items().forEach(item -> {
            if (item.purpose().ledger() == Ledger.CONTRIBUTION) {
                events.add(new DomainEvent.ContributionPaymentReceived(
                        transaction.id(),
                        transaction.origin().memberId(),
                        item,
                        transaction.origin().businessDate(),
                        at));
            }
            if (item.purpose().isLoan()) {
                events.add(new DomainEvent.LoanPaymentReceived(
                        transaction.id(),
                        transaction.origin().memberId(),
                        item,
                        transaction.origin().businessDate(),
                        at));
            }
        });
        return events;
    }

    static List<DomainEvent> reversed(ReversalId reversalId, Transaction original, Instant at) {
        List<DomainEvent> events = new ArrayList<>();
        original.items().items().forEach(item -> {
            if (item.purpose().ledger() == Ledger.CONTRIBUTION) {
                events.add(new DomainEvent.ContributionPaymentReversed(
                        reversalId, original.id(), original.origin().memberId(), item, at));
            }
            if (item.purpose().isLoan()) {
                events.add(new DomainEvent.LoanPaymentReversed(
                        reversalId, original.id(), original.origin().memberId(), item, at));
            }
        });
        return events;
    }
}

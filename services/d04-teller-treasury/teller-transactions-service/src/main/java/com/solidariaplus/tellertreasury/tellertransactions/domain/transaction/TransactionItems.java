package com.solidariaplus.tellertreasury.tellertransactions.domain.transaction;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

public record TransactionItems(List<TransactionItem> items) {

    public TransactionItems {
        items = List.copyOf(items);
        if (items.isEmpty()) {
            throw DomainException.invalid("At least one item is required");
        }
        if (items.stream().map(i -> i.purpose().direction()).distinct().count() > 1) {
            throw DomainException.invalid("Cash cannot be received and paid in the same operation");
        }
        // The transaction records a single movement of MS-03
        if (items.stream().filter(i -> i.purpose().ledger() == Ledger.SAVINGS).count() > 1) {
            throw DomainException.invalid("Only one savings item per operation");
        }
    }

    public static TransactionItems collection(List<TransactionItem> items, MoneyCents cashReceived) {
        TransactionItems collection = new TransactionItems(items);
        if (collection.direction() != Direction.IN) {
            throw DomainException.invalid("A collection only receives cash");
        }
        if (!collection.total().equals(cashReceived)) {
            throw new DomainException(
                    DomainException.Code.TELLER_ITEMS_TOTAL_MISMATCH, "Cash differs from the sum of the items");
        }
        return collection;
    }

    public static TransactionItems withdrawal(UUID itemId, MoneyCents amount) {
        return new TransactionItems(List.of(new TransactionItem(itemId, Purpose.SAVINGS_WITHDRAWAL, amount, null)));
    }

    public MoneyCents total() {
        return items.stream().map(TransactionItem::amount).reduce(MoneyCents.ZERO, MoneyCents::plus);
    }

    public Direction direction() {
        return items.getFirst().purpose().direction();
    }

    public boolean includes(Ledger ledger) {
        return items.stream().anyMatch(i -> i.purpose().ledger() == ledger);
    }

    TransactionItems reissued(Supplier<UUID> itemIds) {
        return new TransactionItems(items.stream()
                .map(i -> new TransactionItem(itemIds.get(), i.purpose(), i.amount(), i.loanId()))
                .toList());
    }

    boolean sameContentAs(TransactionItems other) {
        return content().equals(other.content());
    }

    private List<String> content() {
        return items.stream()
                .map(i -> i.purpose() + ":" + i.amount().value() + ":" + i.loanId())
                .sorted()
                .toList();
    }
}

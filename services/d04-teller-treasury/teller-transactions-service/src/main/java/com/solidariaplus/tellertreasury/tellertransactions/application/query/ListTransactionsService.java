package com.solidariaplus.tellertreasury.tellertransactions.application.query;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ListTransactionsUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ReversalPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.member.Viewer;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.util.List;

public final class ListTransactionsService implements ListTransactionsUseCase {

    private static final int MAX_PAGE_SIZE = 100;

    private final TransactionPort transactions;
    private final ReversalPort reversals;

    public ListTransactionsService(TransactionPort transactions, ReversalPort reversals) {
        this.transactions = transactions;
        this.reversals = reversals;
    }

    @Override
    public Page list(TransactionPort.Filter filter, int first, String after, Viewer viewer) {
        if (filter.sessionId() == null && filter.businessDate() == null) {
            throw DomainException.invalid("A session or a business date is required");
        }
        if (first < 1 || first > MAX_PAGE_SIZE) {
            throw DomainException.invalid("The page size must be between 1 and " + MAX_PAGE_SIZE);
        }
        List<Transaction> found = transactions.list(filter, first + 1, after);
        List<Row> rows = found.stream().limit(first).map(t -> row(t, viewer)).toList();
        String endCursor = rows.isEmpty()
                ? null
                : rows.getLast().transaction().id().value().toString();
        return new Page(rows, endCursor, found.size() > first);
    }

    @Override
    public List<Row> unresolvedOf(Subject teller, Viewer viewer) {
        return transactions.findUnresolvedOf(teller, MAX_PAGE_SIZE).stream()
                .map(t -> row(t, viewer))
                .toList();
    }

    private Row row(Transaction transaction, Viewer viewer) {
        return new Row(
                transaction,
                viewer.referenceOf(transaction.origin().memberId()),
                reversals.findByTransaction(transaction.id()).orElse(null));
    }
}

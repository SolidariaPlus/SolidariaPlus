package com.solidariaplus.tellertreasury.tellertransactions.adapter.in.graphql;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ListTransactionsUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.ReversalStatus;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionItem;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionKind;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionStatus;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/** Shapes of the GraphQL contract. */
final class Views {

    record Receipt(
            UUID transactionId,
            String folio,
            TransactionKind kind,
            TransactionStatus status,
            long total,
            List<ReceiptItem> items,
            String verificationCode,
            OffsetDateTime recordedAt) {}

    record ReceiptItem(Purpose purpose, long amount, UUID loanId) {}

    record ReversalView(
            UUID reversalId,
            UUID transactionId,
            ReversalStatus status,
            String reason,
            String failedStep,
            OffsetDateTime requestedAt) {}

    record TellerTransaction(Receipt receipt, UUID sessionId, String memberReference, ReversalView reversal) {}

    record ReceiptPage(List<Receipt> nodes, String endCursor, boolean hasNextPage) {}

    record TransactionPage(List<TellerTransaction> nodes, String endCursor, boolean hasNextPage) {}

    private Views() {}

    static Receipt receipt(Transaction transaction) {
        return new Receipt(
                transaction.id().value(),
                transaction.folio().map(Object::toString).orElse(null),
                transaction.kind(),
                transaction.status(),
                transaction.total().value(),
                transaction.items().items().stream().map(Views::item).toList(),
                transaction.verificationCode().map(code -> code.value()).orElse(null),
                time(transaction.origin().createdAt()));
    }

    /** No cash changes hands until MS-03 has answered (ADR-023). */
    static Receipt settled(Transaction transaction) {
        if (!transaction.isSettled()) {
            throw new UnresolvedOperationException(transaction.id().value());
        }
        if (transaction.folio().isEmpty()) {
            throw new DomainException(DomainException.Code.MEMBER_NOT_ELIGIBLE, "The operation was rejected");
        }
        return receipt(transaction);
    }

    static ReversalView reversal(Reversal reversal) {
        return new ReversalView(
                reversal.id().value(),
                reversal.transactionId().value(),
                reversal.status(),
                reversal.reason(),
                reversal.failedStep().map(Enum::name).orElse(null),
                time(reversal.requestedAt()));
    }

    static TransactionPage page(ListTransactionsUseCase.Page page) {
        return new TransactionPage(transactions(page.rows()), page.endCursor(), page.hasNextPage());
    }

    static List<TellerTransaction> transactions(List<ListTransactionsUseCase.Row> rows) {
        return rows.stream()
                .map(row -> new TellerTransaction(
                        receipt(row.transaction()),
                        row.transaction().origin().sessionId().value(),
                        row.memberReference(),
                        row.reversal() == null ? null : reversal(row.reversal())))
                .toList();
    }

    static OffsetDateTime time(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static ReceiptItem item(TransactionItem item) {
        return new ReceiptItem(item.purpose(), item.amount().value(), item.loanId());
    }
}

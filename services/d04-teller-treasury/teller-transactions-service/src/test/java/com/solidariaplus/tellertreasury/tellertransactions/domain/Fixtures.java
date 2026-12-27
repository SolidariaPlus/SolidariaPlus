package com.solidariaplus.tellertreasury.tellertransactions.domain;

import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.VerificationCode;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionItem;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionItems;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionOrigin;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class Fixtures {

    public static final Instant NOW = Instant.parse("2026-10-01T14:00:00Z");
    public static final Subject TELLER = new Subject("teller-1");
    public static final Subject BOARD = new Subject("board-1");
    public static final MemberId MEMBER = new MemberId(UUID.fromString("01a0c40d-4880-707d-a8a4-fef90e013f3d"));
    public static final SessionId SESSION = new SessionId(UUID.randomUUID());

    private Fixtures() {}

    public static MoneyCents cents(long value) {
        return new MoneyCents(value);
    }

    public static TransactionItem item(Purpose purpose, long amount) {
        UUID loanId = purpose.isLoan() ? UUID.randomUUID() : null;
        return new TransactionItem(UUID.randomUUID(), purpose, cents(amount), loanId);
    }

    public static TransactionOrigin origin() {
        return new TransactionOrigin(SESSION, "ST-01", TELLER, MEMBER, LocalDate.of(2026, 10, 1), NOW);
    }

    public static Transaction pending(TransactionItem... items) {
        return Transaction.pending(
                TransactionId.random(), UUID.randomUUID(), origin(), new TransactionItems(List.of(items)), null);
    }

    public static Transaction completed(TransactionItem... items) {
        Transaction transaction = pending(items);
        complete(transaction);
        return transaction;
    }

    public static void complete(Transaction transaction) {
        transaction.recordMovement(UUID.randomUUID());
        transaction.complete(new Folio(2026, 1), VerificationCode.of(new byte[] {1, 2}), NOW);
    }
}

package com.solidariaplus.tellertreasury.tellertransactions.application.query;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetReceiptUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ListMyReceiptsUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.VerifyReceiptUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.HmacPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.member.Viewer;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.ReceiptContent;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.VerificationCode;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.util.List;

public final class ReceiptQueryService implements GetReceiptUseCase, VerifyReceiptUseCase, ListMyReceiptsUseCase {

    private static final int MAX_PAGE_SIZE = 100;

    private final TransactionPort transactions;
    private final HmacPort hmac;

    public ReceiptQueryService(TransactionPort transactions, HmacPort hmac) {
        this.transactions = transactions;
        this.hmac = hmac;
    }

    @Override
    public Transaction receipt(Folio folio, Viewer viewer) {
        Transaction transaction = transactions
                .findByFolio(folio)
                .orElseThrow(() -> new DomainException(DomainException.Code.NOT_FOUND, "Receipt not found"));
        viewer.ensureCanRead(transaction.origin().memberId());
        return transaction;
    }

    @Override
    public Receipts receipts(MemberId member, int first, String after) {
        if (first < 1 || first > MAX_PAGE_SIZE) {
            throw DomainException.invalid("The page size must be between 1 and " + MAX_PAGE_SIZE);
        }
        List<Transaction> found = transactions.receiptsOf(member, first + 1, after);
        List<Transaction> rows = found.stream().limit(first).toList();
        String endCursor = rows.isEmpty() ? null : rows.getLast().id().value().toString();
        return new Receipts(rows, endCursor, found.size() > first);
    }

    @Override
    public boolean verify(Folio folio, MoneyCents total, String verificationCode, Viewer viewer) {
        return transactions
                .findByFolio(folio)
                .filter(transaction -> {
                    viewer.ensureCanRead(transaction.origin().memberId());
                    byte[] content = ReceiptContent.of(folio, transaction.id(), total);
                    return VerificationCode.of(hmac.sign(HmacPort.Key.RECEIPT, content))
                            .matches(verificationCode);
                })
                .isPresent();
    }
}

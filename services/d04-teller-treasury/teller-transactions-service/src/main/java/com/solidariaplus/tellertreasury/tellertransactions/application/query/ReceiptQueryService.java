package com.solidariaplus.tellertreasury.tellertransactions.application.query;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetReceiptUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.VerifyReceiptUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.HmacPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.member.Viewer;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.ReceiptContent;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.VerificationCode;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;

public final class ReceiptQueryService implements GetReceiptUseCase, VerifyReceiptUseCase {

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

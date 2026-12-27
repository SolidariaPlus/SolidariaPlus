package com.solidariaplus.tellertreasury.tellertransactions.application.command;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.FolioPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.HmacPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.ReceiptContent;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.VerificationCode;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.time.Clock;

/** Completes a transaction with its folio and signature; call it inside a unit of work. */
public final class ReceiptIssuer {

    private final FolioPort folios;
    private final HmacPort hmac;
    private final Clock clock;

    public ReceiptIssuer(FolioPort folios, HmacPort hmac, Clock clock) {
        this.folios = folios;
        this.hmac = hmac;
        this.clock = clock;
    }

    void issue(Transaction transaction) {
        Folio folio = folios.next(transaction.origin().businessDate().getYear());
        byte[] content = ReceiptContent.of(folio, transaction.id(), transaction.total());
        VerificationCode code = VerificationCode.of(hmac.sign(HmacPort.Key.RECEIPT, content));
        transaction.complete(folio, code, clock.instant());
    }
}

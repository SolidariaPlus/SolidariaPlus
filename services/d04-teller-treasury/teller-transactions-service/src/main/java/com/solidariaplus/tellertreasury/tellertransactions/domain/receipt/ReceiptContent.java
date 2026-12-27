package com.solidariaplus.tellertreasury.tellertransactions.domain.receipt;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import java.nio.charset.StandardCharsets;

/** Bytes signed for the verification code of a receipt (RF-08-14). */
public final class ReceiptContent {

    private ReceiptContent() {}

    public static byte[] of(Folio folio, TransactionId id, MoneyCents total) {
        return String.join("|", folio.toString(), id.value().toString(), Long.toString(total.value()))
                .getBytes(StandardCharsets.UTF_8);
    }
}

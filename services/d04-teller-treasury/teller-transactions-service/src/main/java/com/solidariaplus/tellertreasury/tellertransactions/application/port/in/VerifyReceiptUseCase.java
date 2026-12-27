package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.member.Viewer;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;

public interface VerifyReceiptUseCase {

    boolean verify(Folio folio, MoneyCents total, String verificationCode, Viewer viewer);
}

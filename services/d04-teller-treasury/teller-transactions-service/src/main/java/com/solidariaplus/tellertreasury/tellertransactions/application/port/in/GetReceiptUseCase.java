package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import com.solidariaplus.tellertreasury.tellertransactions.domain.member.Viewer;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;

public interface GetReceiptUseCase {

    Transaction receipt(Folio folio, Viewer viewer);
}

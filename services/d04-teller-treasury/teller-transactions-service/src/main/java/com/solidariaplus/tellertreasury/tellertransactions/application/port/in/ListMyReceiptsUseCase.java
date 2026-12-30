package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.util.List;

public interface ListMyReceiptsUseCase {

    record Receipts(List<Transaction> rows, String endCursor, boolean hasNextPage) {}

    Receipts receipts(MemberId member, int first, String after);
}

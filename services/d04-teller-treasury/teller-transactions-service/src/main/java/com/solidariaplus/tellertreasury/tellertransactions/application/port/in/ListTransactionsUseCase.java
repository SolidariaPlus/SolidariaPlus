package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.member.Viewer;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.util.List;

public interface ListTransactionsUseCase {

    record Row(Transaction transaction, String memberReference, Reversal reversal) {}

    record Page(List<Row> rows, String endCursor, boolean hasNextPage) {}

    Page list(TransactionPort.Filter filter, int first, String after, Viewer viewer);

    /** Of any session of the teller: what they may still send again. */
    List<Row> unresolvedOf(Subject teller, Viewer viewer);
}

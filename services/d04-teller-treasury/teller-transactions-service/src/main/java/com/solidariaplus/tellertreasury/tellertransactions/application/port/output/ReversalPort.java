package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;
import java.util.List;
import java.util.Optional;

public interface ReversalPort {

    void save(Reversal reversal);

    Optional<Reversal> findById(ReversalId id);

    /** Locked until the unit of work ends. */
    Optional<Reversal> lockById(ReversalId id);

    /** IN_PROGRESS reversals whose savings compensation has no result yet. */
    List<Reversal> findAwaitingSavings(int limit);

    Optional<Reversal> findByTransaction(TransactionId id);
}

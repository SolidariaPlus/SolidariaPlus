package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;
import java.util.Optional;

public interface ReversalPort {

    void save(Reversal reversal);

    Optional<Reversal> findById(ReversalId id);

    Optional<Reversal> findByTransaction(TransactionId id);
}

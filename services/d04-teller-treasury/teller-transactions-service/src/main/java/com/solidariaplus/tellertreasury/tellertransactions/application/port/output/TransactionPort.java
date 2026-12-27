package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.ReversalStatus;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionPort {

    /** Null fields do not filter. */
    record Filter(SessionId sessionId, LocalDate businessDate, ReversalStatus reversalStatus) {}

    enum ResolverOutcome {
        RECORDED,
        REJECTED,
        NO_ANSWER
    }

    void save(Transaction transaction);

    Optional<Transaction> findById(TransactionId id);

    Optional<Transaction> findByIdempotencyKey(UUID idempotencyKey);

    Optional<Transaction> findByFolio(Folio folio);

    List<Transaction> findBySession(SessionId sessionId);

    List<Transaction> list(Filter filter, int limit, String after);

    List<Transaction> findUncertain(int limit);

    void recordResolverAttempt(TransactionId id, ResolverOutcome outcome);
}

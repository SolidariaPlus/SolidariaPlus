package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.ReversalStatus;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.CashFlow;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.time.Instant;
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

    /** Locked until the unit of work ends. */
    Optional<Transaction> lockById(TransactionId id);

    Optional<Transaction> findReversalOf(TransactionId originalId);

    Optional<Transaction> findByIdempotencyKey(UUID idempotencyKey);

    Optional<Transaction> findByFolio(Folio folio);

    /** Operations of the teller that MS-03 has not answered, oldest first. */
    List<Transaction> findUnresolvedOf(Subject teller, int limit);

    /** Aggregated by the store: the cost of an operation must not grow with the session. */
    List<CashFlow> cashFlows(SessionId sessionId);

    List<Transaction> list(Filter filter, int limit, String after);

    /** Those of the member that have a folio, newest first. */
    List<Transaction> receiptsOf(MemberId member, int limit, String after);

    /** Operations only: UNRESOLVED ones and PENDING ones created before the cutoff. */
    List<Transaction> findUncertain(Instant pendingBefore, int limit);

    void recordResolverAttempt(TransactionId id, ResolverOutcome outcome);

    int countResolverAttempts(TransactionId id);
}

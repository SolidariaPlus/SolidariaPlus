package com.solidariaplus.tellertreasury.tellertransactions.adapter.output.persistence;

import static com.solidariaplus.tellertreasury.tellertransactions.adapter.output.persistence.SqlTypes.instant;
import static com.solidariaplus.tellertreasury.tellertransactions.adapter.output.persistence.SqlTypes.timestamp;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.OutboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.VerificationCode;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.CashFlow;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Direction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionItem;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionItems;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionKind;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionOrigin;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@OutboundAdapter
public class JdbcTransactionAdapter implements TransactionPort {

    private static final String SELECT = """
            SELECT t.transaction_id, t.idempotency_key, t.folio, t.session_id, t.station_id, t.teller_sub,
                   t.member_id, t.status, t.movement_id, t.reverses_transaction_id, t.verification_hmac,
                   t.withdrawal_attestation, t.business_date, t.created_at, t.completed_at
            FROM transactions t
            """;

    private final JdbcClient jdbc;

    public JdbcTransactionAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Only the outcome of a transaction changes; the request and its items are written once. */
    @Override
    @Transactional
    public void save(Transaction transaction) {
        try {
            upsert(transaction);
        } catch (DuplicateKeyException e) {
            // Another request with the same idempotency key won the race
            throw new DomainException(
                    DomainException.Code.CONCURRENT_MODIFICATION, "The operation is already being recorded");
        }
        transaction.items().items().forEach(item -> insert(transaction.id(), item));
    }

    @Override
    public Optional<Transaction> findById(TransactionId id) {
        return one(SELECT + "WHERE t.transaction_id = :value", id.value());
    }

    @Override
    public Optional<Transaction> lockById(TransactionId id) {
        return one(SELECT + "WHERE t.transaction_id = :value FOR UPDATE", id.value());
    }

    @Override
    public Optional<Transaction> findReversalOf(TransactionId originalId) {
        return one(SELECT + "WHERE t.reverses_transaction_id = :value", originalId.value());
    }

    @Override
    public Optional<Transaction> findByIdempotencyKey(UUID idempotencyKey) {
        return one(SELECT + "WHERE t.idempotency_key = :value", idempotencyKey);
    }

    @Override
    public Optional<Transaction> findByFolio(Folio folio) {
        return one(SELECT + "WHERE t.folio = :value", folio.toString());
    }

    @Override
    public List<Transaction> findUnresolvedOf(Subject teller, int limit) {
        return load(jdbc.sql(SELECT + """
                        WHERE t.kind = 'OPERATION' AND t.status = 'UNRESOLVED' AND t.teller_sub = :teller
                        ORDER BY t.created_at, t.transaction_id LIMIT :limit
                        """).param("teller", teller.value()).param("limit", limit));
    }

    @Override
    public List<CashFlow> cashFlows(SessionId sessionId) {
        return jdbc.sql("""
                        SELECT reverses_transaction_id IS NOT NULL AS reversal, direction, status,
                               SUM(total_cents) AS total, COUNT(*) AS transactions
                        FROM transactions WHERE session_id = :session GROUP BY 1, 2, 3
                        """)
                .param("session", sessionId.value())
                .query((row, index) -> new CashFlow(
                        row.getBoolean("reversal") ? TransactionKind.REVERSAL : TransactionKind.OPERATION,
                        Direction.valueOf(row.getString("direction")),
                        TransactionStatus.valueOf(row.getString("status")),
                        new MoneyCents(row.getLong("total")),
                        row.getInt("transactions")))
                .list();
    }

    @Override
    public List<Transaction> list(Filter filter, int limit, String after) {
        return load(jdbc.sql(SELECT + """
                        WHERE (:session::uuid IS NULL OR t.session_id = :session::uuid)
                          AND (:date::date IS NULL OR t.business_date = :date::date)
                          AND (:reversal::text IS NULL OR EXISTS (SELECT 1 FROM reversals r
                                WHERE r.transaction_id = t.transaction_id AND r.status = :reversal::text))
                          AND (:after::text IS NULL OR (t.created_at, t.transaction_id) >
                                (SELECT created_at, transaction_id FROM transactions
                                 WHERE transaction_id::text = :after::text))
                        ORDER BY t.created_at, t.transaction_id LIMIT :limit
                        """)
                .param(
                        "session",
                        filter.sessionId() == null ? null : filter.sessionId().value(),
                        Types.OTHER)
                .param("date", filter.businessDate(), Types.DATE)
                .param(
                        "reversal",
                        filter.reversalStatus() == null
                                ? null
                                : filter.reversalStatus().name(),
                        Types.VARCHAR)
                .param("after", after, Types.VARCHAR)
                .param("limit", limit));
    }

    @Override
    public List<Transaction> receiptsOf(MemberId member, int limit, String after) {
        return load(jdbc.sql(SELECT + """
                        WHERE t.member_id = :member AND t.folio IS NOT NULL
                          AND (:after::text IS NULL OR (t.created_at, t.transaction_id) <
                                (SELECT created_at, transaction_id FROM transactions
                                 WHERE transaction_id::text = :after::text))
                        ORDER BY t.created_at DESC, t.transaction_id DESC LIMIT :limit
                        """)
                .param("member", member.value())
                .param("after", after, Types.VARCHAR)
                .param("limit", limit));
    }

    @Override
    public List<Transaction> findUncertain(Instant pendingBefore, int limit) {
        return load(
                jdbc.sql(SELECT + """
                        WHERE t.kind = 'OPERATION'
                          AND (t.status = 'UNRESOLVED' OR (t.status = 'PENDING' AND t.created_at < :before))
                        ORDER BY t.created_at, t.transaction_id LIMIT :limit
                        """).param("before", timestamp(pendingBefore)).param("limit", limit));
    }

    @Override
    public void recordResolverAttempt(TransactionId id, ResolverOutcome outcome) {
        jdbc.sql("""
                        INSERT INTO resolver_attempts (transaction_id, attempt, outcome)
                        SELECT :id, COALESCE(MAX(attempt), 0) + 1, :outcome
                        FROM resolver_attempts WHERE transaction_id = :id
                        ON CONFLICT DO NOTHING
                        """).param("id", id.value()).param("outcome", outcome.name()).update();
    }

    @Override
    public int countResolverAttempts(TransactionId id) {
        return jdbc.sql("SELECT COUNT(*) FROM resolver_attempts WHERE transaction_id = :id")
                .param("id", id.value())
                .query(Integer.class)
                .single();
    }

    private void upsert(Transaction transaction) {
        TransactionOrigin origin = transaction.origin();
        jdbc.sql("""
                        INSERT INTO transactions (transaction_id, idempotency_key, folio, session_id, station_id,
                            teller_sub, member_id, kind, direction, total_cents, status, movement_id,
                            reverses_transaction_id, verification_hmac, withdrawal_attestation, business_date,
                            created_at, completed_at)
                        VALUES (:id, :key, :folio, :session, :station, :teller, :member, :kind, :direction, :total,
                            :status, :movement, :reverses, :code, :attestation, :date, :createdAt, :completedAt)
                        ON CONFLICT (transaction_id) DO UPDATE SET folio = EXCLUDED.folio, status = EXCLUDED.status,
                            movement_id = EXCLUDED.movement_id, verification_hmac = EXCLUDED.verification_hmac,
                            completed_at = EXCLUDED.completed_at
                        """)
                .param("id", transaction.id().value())
                .param("key", transaction.idempotencyKey())
                .param("folio", transaction.folio().map(Folio::toString).orElse(null), Types.VARCHAR)
                .param("session", origin.sessionId().value())
                .param("station", origin.stationId())
                .param("teller", origin.teller().value())
                .param("member", origin.memberId().value())
                .param("kind", transaction.kind().name())
                .param("direction", transaction.direction().name())
                .param("total", transaction.total().value())
                .param("status", transaction.status().name())
                .param("movement", transaction.movementId().orElse(null), Types.OTHER)
                .param(
                        "reverses",
                        transaction.reverses().map(TransactionId::value).orElse(null),
                        Types.OTHER)
                .param(
                        "code",
                        transaction
                                .verificationCode()
                                .map(code -> HexFormat.of().parseHex(code.value()))
                                .orElse(null),
                        Types.BINARY)
                .param("attestation", transaction.authorizationNote().orElse(null), Types.VARCHAR)
                .param("date", origin.businessDate())
                .param("createdAt", timestamp(origin.createdAt()))
                .param("completedAt", timestamp(transaction.completedAt().orElse(null)), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
    }

    private void insert(TransactionId transaction, TransactionItem item) {
        jdbc.sql("""
                        INSERT INTO transaction_items (item_id, transaction_id, purpose, amount_cents, loan_id)
                        VALUES (:id, :transaction, :purpose, :amount, :loan)
                        ON CONFLICT (item_id) DO NOTHING
                        """)
                .param("id", item.itemId())
                .param("transaction", transaction.value())
                .param("purpose", item.purpose().name())
                .param("amount", item.amount().value())
                .param("loan", item.loanId(), Types.OTHER)
                .update();
    }

    private Optional<Transaction> one(String sql, Object value) {
        return load(jdbc.sql(sql).param("value", value)).stream().findFirst();
    }

    /** Reads the rows and then all their items in one query. */
    private List<Transaction> load(JdbcClient.StatementSpec query) {
        List<Row> rows = query.query(JdbcTransactionAdapter::row).list();
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<TransactionItem>> items = jdbc
                .sql("""
                        SELECT transaction_id, item_id, purpose, amount_cents, loan_id FROM transaction_items
                        WHERE transaction_id IN (:ids) ORDER BY transaction_id, item_id
                        """)
                .param("ids", rows.stream().map(Row::id).toList())
                .query((row, index) -> Map.entry(
                        row.getObject("transaction_id", UUID.class),
                        new TransactionItem(
                                row.getObject("item_id", UUID.class),
                                Purpose.valueOf(row.getString("purpose")),
                                new MoneyCents(row.getLong("amount_cents")),
                                row.getObject("loan_id", UUID.class))))
                .list()
                .stream()
                .collect(Collectors.groupingBy(
                        Map.Entry::getKey, Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
        return rows.stream().map(row -> row.toTransaction(items.get(row.id()))).toList();
    }

    private record Row(
            UUID id,
            UUID idempotencyKey,
            TransactionOrigin origin,
            UUID reverses,
            String attestation,
            Transaction.Outcome outcome) {

        Transaction toTransaction(List<TransactionItem> items) {
            return Transaction.restore(
                    new TransactionId(id),
                    idempotencyKey,
                    origin,
                    new TransactionItems(items),
                    reverses == null ? null : new TransactionId(reverses),
                    attestation,
                    outcome);
        }
    }

    private static Row row(ResultSet row, int index) throws SQLException {
        String folio = row.getString("folio");
        byte[] code = row.getBytes("verification_hmac");
        return new Row(
                row.getObject("transaction_id", UUID.class),
                row.getObject("idempotency_key", UUID.class),
                new TransactionOrigin(
                        new SessionId(row.getObject("session_id", UUID.class)),
                        row.getString("station_id"),
                        new Subject(row.getString("teller_sub")),
                        new MemberId(row.getObject("member_id", UUID.class)),
                        row.getObject("business_date", LocalDate.class),
                        instant(row, "created_at")),
                row.getObject("reverses_transaction_id", UUID.class),
                row.getString("withdrawal_attestation"),
                new Transaction.Outcome(
                        TransactionStatus.valueOf(row.getString("status")),
                        folio == null ? null : Folio.parse(folio),
                        code == null ? null : VerificationCode.of(code),
                        row.getObject("movement_id", UUID.class),
                        instant(row, "completed_at")));
    }
}

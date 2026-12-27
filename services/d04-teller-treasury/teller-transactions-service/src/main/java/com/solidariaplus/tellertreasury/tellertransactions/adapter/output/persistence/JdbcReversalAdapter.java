package com.solidariaplus.tellertreasury.tellertransactions.adapter.output.persistence;

import static com.solidariaplus.tellertreasury.tellertransactions.adapter.output.persistence.SqlTypes.instant;
import static com.solidariaplus.tellertreasury.tellertransactions.adapter.output.persistence.SqlTypes.timestamp;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.OutboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ReversalPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.CompensationStep;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.ReversalStatus;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.StepStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@OutboundAdapter
public class JdbcReversalAdapter implements ReversalPort {

    private static final String SELECT = """
            SELECT r.reversal_id, r.transaction_id, r.reason, r.requested_by_sub, r.authorized_by_sub, r.status,
                   r.requested_at, r.authorized_at, r.completed_at
            FROM reversals r
            """;

    private final JdbcClient jdbc;

    public JdbcReversalAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void save(Reversal reversal) {
        try {
            upsert(reversal);
        } catch (DuplicateKeyException e) {
            throw new DomainException(
                    DomainException.Code.CONCURRENT_MODIFICATION, "The transaction already has a reversal");
        }
        reversal.itemSteps()
                .forEach((step, items) -> items.forEach((item, status) -> upsert(reversal.id(), step, item, status)));
    }

    @Override
    public Optional<Reversal> findById(ReversalId id) {
        return load(jdbc.sql(SELECT + "WHERE r.reversal_id = :id").param("id", id.value())).stream()
                .findFirst();
    }

    @Override
    public Optional<Reversal> lockById(ReversalId id) {
        return load(jdbc.sql(SELECT + "WHERE r.reversal_id = :id FOR UPDATE").param("id", id.value())).stream()
                .findFirst();
    }

    @Override
    public List<Reversal> findAwaitingSavings(int limit) {
        return load(jdbc.sql(SELECT + """
                        WHERE r.status = 'IN_PROGRESS' AND EXISTS (SELECT 1 FROM reversal_steps s
                              WHERE s.reversal_id = r.reversal_id AND s.step = 'SAVINGS_MOVEMENT'
                                AND s.status = 'PENDING')
                        ORDER BY r.requested_at, r.reversal_id LIMIT :limit
                        """).param("limit", limit));
    }

    @Override
    public Optional<Reversal> findByTransaction(TransactionId id) {
        return load(jdbc.sql(SELECT + "WHERE r.transaction_id = :id").param("id", id.value())).stream()
                .findFirst();
    }

    private void upsert(Reversal reversal) {
        jdbc.sql("""
                        INSERT INTO reversals (reversal_id, transaction_id, reason, requested_by_sub,
                            authorized_by_sub, status, failed_step, requested_at, authorized_at, completed_at)
                        VALUES (:id, :transaction, :reason, :requester, :authorizer, :status, :failedStep,
                            :requestedAt, :authorizedAt, :completedAt)
                        ON CONFLICT (reversal_id) DO UPDATE SET authorized_by_sub = EXCLUDED.authorized_by_sub,
                            status = EXCLUDED.status, failed_step = EXCLUDED.failed_step,
                            authorized_at = EXCLUDED.authorized_at, completed_at = EXCLUDED.completed_at
                        """)
                .param("id", reversal.id().value())
                .param("transaction", reversal.transactionId().value())
                .param("reason", reversal.reason())
                .param("requester", reversal.requester().value())
                .param("authorizer", reversal.authorizer().map(Subject::value).orElse(null), Types.VARCHAR)
                .param("status", reversal.status().name())
                .param("failedStep", reversal.failedStep().map(Enum::name).orElse(null), Types.VARCHAR)
                .param("requestedAt", timestamp(reversal.requestedAt()))
                .param("authorizedAt", timestamp(reversal.authorizedAt().orElse(null)), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("completedAt", timestamp(reversal.completedAt().orElse(null)), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
    }

    private void upsert(ReversalId reversal, CompensationStep step, UUID item, StepStatus status) {
        jdbc.sql("""
                        INSERT INTO reversal_steps (reversal_id, step, item_id, status)
                        VALUES (:reversal, :step, :item, :status)
                        ON CONFLICT (reversal_id, step, item_id)
                        DO UPDATE SET status = EXCLUDED.status, updated_at = now()
                        WHERE reversal_steps.status <> EXCLUDED.status
                        """)
                .param("reversal", reversal.value())
                .param("step", step.name())
                .param("item", item)
                .param("status", status.name())
                .update();
    }

    private List<Reversal> load(JdbcClient.StatementSpec query) {
        return query.query(JdbcReversalAdapter::row).list().stream()
                .map(row -> row.toReversal(stepsOf(row.id())))
                .toList();
    }

    private Map<CompensationStep, Map<UUID, StepStatus>> stepsOf(UUID reversalId) {
        Map<CompensationStep, Map<UUID, StepStatus>> steps = new EnumMap<>(CompensationStep.class);
        jdbc.sql("SELECT step, item_id, status FROM reversal_steps WHERE reversal_id = :id ORDER BY item_id")
                .param("id", reversalId)
                .query(row -> {
                    steps.computeIfAbsent(
                                    CompensationStep.valueOf(row.getString("step")), step -> new LinkedHashMap<>())
                            .put(row.getObject("item_id", UUID.class), StepStatus.valueOf(row.getString("status")));
                });
        return steps;
    }

    private record Row(
            UUID id,
            UUID transactionId,
            String reason,
            String requester,
            String authorizer,
            ReversalStatus status,
            Instant requestedAt,
            Instant authorizedAt,
            Instant completedAt) {

        Reversal toReversal(Map<CompensationStep, Map<UUID, StepStatus>> steps) {
            return Reversal.restore(
                    new ReversalId(id),
                    new TransactionId(transactionId),
                    reason,
                    new Subject(requester),
                    requestedAt,
                    new Reversal.Progress(
                            status,
                            authorizer == null ? null : new Subject(authorizer),
                            authorizedAt,
                            completedAt,
                            steps));
        }
    }

    private static Row row(ResultSet row, int index) throws SQLException {
        return new Row(
                row.getObject("reversal_id", UUID.class),
                row.getObject("transaction_id", UUID.class),
                row.getString("reason"),
                row.getString("requested_by_sub"),
                row.getString("authorized_by_sub"),
                ReversalStatus.valueOf(row.getString("status")),
                instant(row, "requested_at"),
                instant(row, "authorized_at"),
                instant(row, "completed_at"));
    }
}

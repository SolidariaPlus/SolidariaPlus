package com.solidariaplus.savings.interestandcontributions.adapter.output.jdbc;

import com.solidariaplus.savings.interestandcontributions.adapter.config.PersistenceAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RunPort;
import com.solidariaplus.savings.interestandcontributions.domain.run.Run;
import com.solidariaplus.savings.interestandcontributions.domain.run.RunStatus;
import com.solidariaplus.savings.interestandcontributions.domain.run.RunType;
import java.sql.Types;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@PersistenceAdapter
public class JdbcRunAdapter implements RunPort {

    private final JdbcClient jdbc;

    public JdbcRunAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Run> find(RunType type, String key) {
        return jdbc.sql("SELECT * FROM runs WHERE run_type = :type AND run_key = :key")
                .param("type", type.name())
                .param("key", key)
                .query((row, index) -> new Run(
                        row.getObject("run_id", UUID.class),
                        RunType.valueOf(row.getString("run_type")),
                        row.getString("run_key"),
                        RunStatus.valueOf(row.getString("status")),
                        row.getObject("checkpoint", UUID.class),
                        row.getLong("processed"),
                        row.getLong("failed"),
                        SqlTypes.instant(row, "started_at"),
                        SqlTypes.instant(row, "finished_at")))
                .optional();
    }

    @Override
    public void save(Run run) {
        jdbc.sql("""
                        INSERT INTO runs (run_id, run_type, run_key, status, checkpoint, processed, failed,
                                          started_at, finished_at)
                        VALUES (:id, :type, :key, :status, :checkpoint, :processed, :failed, :startedAt, :finishedAt)
                        ON CONFLICT (run_id) DO UPDATE SET
                            status = EXCLUDED.status, checkpoint = EXCLUDED.checkpoint,
                            processed = EXCLUDED.processed, failed = EXCLUDED.failed,
                            finished_at = EXCLUDED.finished_at
                        """)
                .param("id", run.runId())
                .param("type", run.type().name())
                .param("key", run.key())
                .param("status", run.status().name())
                .param("checkpoint", run.checkpoint(), Types.OTHER)
                .param("processed", run.processed())
                .param("failed", run.failed())
                .param("startedAt", SqlTypes.timestamp(run.startedAt()))
                .param("finishedAt", SqlTypes.timestamp(run.finishedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
    }
}

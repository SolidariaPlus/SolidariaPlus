package com.solidariaplus.tellertreasury.tellertransactions.adapter.output.persistence;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.OutboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ProcessedEventPort;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@OutboundAdapter
public class JdbcProcessedEventAdapter implements ProcessedEventPort {

    private final JdbcClient jdbc;

    public JdbcProcessedEventAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean markProcessed(UUID eventId, String eventType) {
        String insert = """
                INSERT INTO processed_events (event_id, event_type) VALUES (:id, :type) ON CONFLICT DO NOTHING
                """;
        return jdbc.sql(insert).param("id", eventId).param("type", eventType).update() == 1;
    }
}

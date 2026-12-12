package com.solidaria.savings.adapter.output.jdbc;

import com.solidaria.savings.application.port.output.ProcessedEventPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Deduplication of consumed events: the insert is the check, so two deliveries cannot both win. */
@Repository
public class JdbcProcessedEventAdapter implements ProcessedEventPort {

    private final JdbcClient jdbc;

    public JdbcProcessedEventAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public boolean markProcessed(String eventId) {
        return jdbc.sql("INSERT INTO processed_events (event_id) VALUES (:id) ON CONFLICT (event_id) DO NOTHING")
                        .param("id", eventId)
                        .update()
                > 0;
    }
}

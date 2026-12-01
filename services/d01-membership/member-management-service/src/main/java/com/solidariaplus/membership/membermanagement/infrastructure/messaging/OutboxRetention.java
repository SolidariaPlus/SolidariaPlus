package com.solidariaplus.membership.membermanagement.infrastructure.messaging;

import com.solidariaplus.membership.membermanagement.infrastructure.config.AppProperties;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes delivered outbox rows and old processed event ids. Pending and unsendable rows are never
 * deleted, nor is the newest delivered member event, which the heartbeat reports.
 */
@Component
public class OutboxRetention {
    private static final Logger LOG = LoggerFactory.getLogger(OutboxRetention.class);

    private final JdbcClient jdbc;
    private final Clock clock;
    private final AppProperties properties;

    public OutboxRetention(JdbcClient jdbc, Clock clock, AppProperties properties) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${app.outbox.cleanup-interval:1h}", initialDelayString = "1m")
    @Transactional
    public void purge() {
        Instant now = clock.instant();
        int events = jdbc.sql("""
                        DELETE FROM outbox
                        WHERE published_at < :cutoff
                          AND event_id IS DISTINCT FROM (
                              SELECT event_id FROM outbox
                              WHERE published_at IS NOT NULL AND topic = 'member-management.events'
                                AND event_type <> 'EligibilityHeartbeat'
                              ORDER BY created_at DESC, event_id DESC LIMIT 1)
                        """)
                .param("cutoff", Timestamp.from(now.minus(properties.outbox().retention())))
                .update();
        int processed = jdbc.sql("DELETE FROM processed_events WHERE processed_at < :cutoff")
                .param("cutoff", Timestamp.from(now.minus(properties.outbox().processedEventsRetention())))
                .update();
        if (events + processed > 0) {
            LOG.info("Retention applied (outbox_rows={}, processed_event_ids={})", events, processed);
        }
    }
}

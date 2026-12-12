-- The relay and the heartbeat read the delivered events on every poll (KAN-66).
CREATE INDEX idx_outbox_published_by_type ON outbox (event_type, published_at) WHERE published_at IS NOT NULL;
CREATE INDEX idx_outbox_published_events ON outbox (created_at DESC, event_id DESC)
    WHERE published_at IS NOT NULL AND event_type <> 'EligibilityHeartbeat';

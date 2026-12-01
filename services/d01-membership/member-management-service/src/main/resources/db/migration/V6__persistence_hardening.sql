-- Indexes for the history tables and member search (KAN-70), and the state of unsendable
-- outbox rows (KAN-73). Additive only, so the previous release keeps working after a rollback.
CREATE INDEX idx_member_status_changes_member ON member_status_changes (member_id, change_number);
CREATE INDEX idx_contact_changes_member ON contact_changes (member_id, changed_at);
CREATE INDEX idx_members_status_number ON members (status, member_number);
CREATE INDEX idx_members_registered_at ON members (registered_at);
CREATE INDEX idx_settlements_member ON settlements (member_id);
CREATE INDEX idx_screening_matches_member ON screening_matches (member_id);
CREATE INDEX idx_processed_events_processed_at ON processed_events (processed_at);

ALTER TABLE outbox ADD COLUMN failed_at TIMESTAMPTZ;
COMMENT ON COLUMN outbox.failed_at IS 'Set when the row can never be sent; the relay skips it';

DROP INDEX idx_outbox_unpublished;
CREATE INDEX idx_outbox_unpublished ON outbox (created_at, event_id)
    WHERE published_at IS NULL AND failed_at IS NULL;

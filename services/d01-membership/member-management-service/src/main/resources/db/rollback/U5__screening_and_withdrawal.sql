DROP INDEX uq_settlements_pending;
DROP INDEX idx_members_not_screened;
ALTER TABLE members DROP COLUMN screened_at;
ALTER TABLE restricted_lists DROP COLUMN entry_count;
ALTER TABLE restricted_lists DROP COLUMN status_changed_at;
ALTER TABLE restricted_lists DROP COLUMN status_detail;
ALTER TABLE restricted_lists DROP COLUMN status;
ALTER TABLE restricted_lists DROP COLUMN upload_expires_at;

-- Restricted-list screening (KAN-69, ADR-081) and voluntary withdrawal (RF-01-14).
ALTER TABLE restricted_lists ADD COLUMN upload_expires_at TIMESTAMPTZ NOT NULL DEFAULT now();
ALTER TABLE restricted_lists ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'PENDING_UPLOAD'
    CHECK (status IN ('PENDING_UPLOAD', 'SCREENING', 'SCREENED', 'REJECTED', 'EXPIRED'));
ALTER TABLE restricted_lists ADD COLUMN status_detail VARCHAR(40);
ALTER TABLE restricted_lists ADD COLUMN status_changed_at TIMESTAMPTZ;
ALTER TABLE restricted_lists ADD COLUMN entry_count INTEGER NOT NULL DEFAULT 0;
COMMENT ON COLUMN restricted_lists.status IS 'Processing state of the uploaded list';
COMMENT ON COLUMN restricted_lists.status_detail IS 'Reason code of a rejection; never a value of the file';

ALTER TABLE members ADD COLUMN screened_at TIMESTAMPTZ;
COMMENT ON COLUMN members.screened_at IS 'When the member was screened on admission (RF-01-18)';
CREATE INDEX idx_members_not_screened ON members (member_id)
    WHERE screened_at IS NULL AND status IN ('ACTIVE', 'SUSPENDED');

-- One withdrawal in progress per member.
CREATE UNIQUE INDEX uq_settlements_pending ON settlements (member_id) WHERE status = 'PENDING_AUTHORIZATION';

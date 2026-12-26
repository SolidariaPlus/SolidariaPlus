-- Copy of the members of MS-01 used to issue dues.
CREATE TABLE member_replica (
    member_id  UUID        PRIMARY KEY,
    active     BOOLEAN     NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_member_replica_active ON member_replica (member_id) WHERE active;

-- Sessions revoked by MS-17 (ADR-083); a row lives as long as the tokens it revokes.
CREATE TABLE revoked_sessions (
    session_id VARCHAR(150) PRIMARY KEY,
    revoked_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ  NOT NULL
);

COMMENT ON COLUMN member_replica.member_id IS 'Member of MS-01';
COMMENT ON COLUMN member_replica.active IS 'Receives ordinary and extraordinary dues';
COMMENT ON COLUMN member_replica.changed_at IS 'Time of the last event applied';
COMMENT ON COLUMN revoked_sessions.session_id IS 'Session id, or sub:<subject> for all sessions';
COMMENT ON COLUMN revoked_sessions.revoked_at IS 'When MS-17 revoked it';
COMMENT ON COLUMN revoked_sessions.expires_at IS 'When the row can be deleted';

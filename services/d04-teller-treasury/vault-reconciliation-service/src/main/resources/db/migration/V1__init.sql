-- vault-reconciliation-service (MS-09): KAN-16 data model trimmed to the reduced scope.

-- Append-only tables reject UPDATE, DELETE and TRUNCATE whoever the user is (ADR-031).
CREATE FUNCTION reject_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'table % is append-only', TG_TABLE_NAME USING ERRCODE = 'insufficient_privilege';
END
$$;

CREATE TABLE vaults (
    vault_id      uuid        NOT NULL PRIMARY KEY,
    name          text        NOT NULL,
    balance_cents bigint      NOT NULL CHECK (balance_cents >= 0),
    updated_at    timestamptz NOT NULL DEFAULT now()
);

-- Vault history (RF-09-07, RNF-09-03)
CREATE TABLE vault_movements (
    movement_id         uuid        NOT NULL PRIMARY KEY,
    vault_id            uuid        NOT NULL REFERENCES vaults (vault_id),
    change_cents        bigint      NOT NULL,
    balance_after_cents bigint      NOT NULL CHECK (balance_after_cents >= 0),
    reason              text        NOT NULL
        CHECK (reason IN ('SESSION_OPENED', 'SESSION_CLOSED', 'ADJUSTMENT_IN', 'ADJUSTMENT_OUT')),
    reference_id        uuid        NOT NULL,
    business_date       date        NOT NULL,
    recorded_at         timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX vault_movements_ix1 ON vault_movements (vault_id);
CREATE INDEX vault_movements_ix2 ON vault_movements (business_date);

CREATE TRIGGER vault_movements_append_only BEFORE UPDATE OR DELETE ON vault_movements
    FOR EACH ROW EXECUTE FUNCTION reject_change();
CREATE TRIGGER vault_movements_no_truncate BEFORE TRUNCATE ON vault_movements
    FOR EACH STATEMENT EXECUTE FUNCTION reject_change();

-- Cash added to or taken from the vault by two people
CREATE TABLE vault_adjustments (
    adjustment_id     uuid        NOT NULL PRIMARY KEY,
    direction         text        NOT NULL CHECK (direction IN ('IN', 'OUT')),
    amount_cents      bigint      NOT NULL CHECK (amount_cents > 0),
    reason            text        NOT NULL,
    requested_by_sub  text        NOT NULL,
    authorized_by_sub text,
    status            text        NOT NULL CHECK (status IN ('REQUESTED', 'AUTHORIZED')),
    business_date     date        NOT NULL,
    created_at        timestamptz NOT NULL DEFAULT now(),
    authorized_at     timestamptz,
    CONSTRAINT vault_adjustments_dual_control
        CHECK (authorized_by_sub IS NULL OR authorized_by_sub <> requested_by_sub)
);

-- Opening while a previous difference is unacknowledged (RF-09-10)
CREATE TABLE opening_authorizations (
    authorization_id  uuid        NOT NULL PRIMARY KEY,
    teller_sub        text        NOT NULL,
    reason            text        NOT NULL,
    authorized_by_sub text        NOT NULL,
    authorized_at     timestamptz NOT NULL DEFAULT now()
);

-- One open session per teller (RF-09-02)
CREATE TABLE till_sessions (
    session_id                  uuid        NOT NULL PRIMARY KEY,
    teller_sub                  text        NOT NULL,
    station_id                  text        NOT NULL,
    status                      text        NOT NULL
        CHECK (status IN ('OPEN', 'RECONCILED', 'DIFFERENCE_PENDING_ACKNOWLEDGEMENT', 'ACKNOWLEDGED')),
    business_date               date        NOT NULL,
    opening_cash_cents          bigint      NOT NULL CHECK (opening_cash_cents >= 0),
    expected_cash_cents         bigint      NOT NULL,
    counted_cash_cents          bigint,
    difference_cents            bigint,
    -- figure of MS-08 at closing (RF-09-06)
    teller_window_summary_cents bigint,
    divergence                  boolean     NOT NULL DEFAULT false,
    opening_authorization_id    uuid        REFERENCES opening_authorizations (authorization_id),
    opened_at                   timestamptz NOT NULL DEFAULT now(),
    closed_at                   timestamptz
);
CREATE UNIQUE INDEX till_sessions_ix1 ON till_sessions (teller_sub) WHERE status = 'OPEN';
CREATE INDEX till_sessions_ix2 ON till_sessions (business_date);
-- an authorization is used once
CREATE UNIQUE INDEX till_sessions_ix3 ON till_sessions (opening_authorization_id);

-- Counts by denomination at opening and closing (RN-04-11)
CREATE TABLE session_counts (
    session_id         uuid    NOT NULL REFERENCES till_sessions (session_id),
    phase              text    NOT NULL CHECK (phase IN ('OPENING', 'CLOSING')),
    denomination_cents integer NOT NULL CHECK (denomination_cents > 0),
    quantity           integer NOT NULL CHECK (quantity >= 0),
    PRIMARY KEY (session_id, phase, denomination_cents)
);

-- Shortages and overages (RF-09-05)
CREATE TABLE session_differences (
    difference_id       uuid        NOT NULL PRIMARY KEY,
    session_id          uuid        NOT NULL UNIQUE REFERENCES till_sessions (session_id),
    difference_type     text        NOT NULL CHECK (difference_type IN ('SHORTAGE', 'OVERAGE')),
    amount_cents        bigint      NOT NULL CHECK (amount_cents > 0),
    justification       text        NOT NULL,
    acknowledged_by_sub text,
    acknowledged_at     timestamptz,
    note                text
);

-- Vault and tills against the accounting cash balance (RF-09-09)
CREATE TABLE daily_reconciliations (
    business_date     date        NOT NULL PRIMARY KEY,
    vault_cents       bigint      NOT NULL,
    tills_cents       bigint      NOT NULL,
    ledger_cash_cents bigint      NOT NULL,
    difference_cents  bigint      NOT NULL,
    reconciled        boolean     NOT NULL,
    explanation       text,
    performed_at      timestamptz NOT NULL DEFAULT now()
);

-- A door opening outside a recorded operation raises an alarm (RF-09-13)
CREATE TABLE vault_operations (
    operation_id  uuid        NOT NULL PRIMARY KEY,
    opened_by_sub text        NOT NULL,
    started_at    timestamptz NOT NULL DEFAULT now(),
    ended_at      timestamptz
);

-- Every door opening, closing and panic alarm
CREATE TABLE device_events (
    event_id    uuid        NOT NULL PRIMARY KEY,
    device_id   text        NOT NULL,
    event_type  text        NOT NULL,
    station_id  text,
    occurred_at timestamptz NOT NULL,
    alarm_id    uuid
);
CREATE INDEX device_events_ix1 ON device_events (occurred_at) WHERE alarm_id IS NOT NULL;

CREATE TRIGGER device_events_append_only BEFORE UPDATE OR DELETE ON device_events
    FOR EACH ROW EXECUTE FUNCTION reject_change();
CREATE TRIGGER device_events_no_truncate BEFORE TRUNCATE ON device_events
    FOR EACH STATEMENT EXECUTE FUNCTION reject_change();

-- Transactional outbox (ADR-045)
CREATE TABLE outbox (
    event_id     uuid        NOT NULL PRIMARY KEY,
    topic        text        NOT NULL,
    event_key    text        NOT NULL,
    event_type   text        NOT NULL,
    payload      jsonb       NOT NULL,
    occurred_at  timestamptz NOT NULL DEFAULT now(),
    published_at timestamptz
);
CREATE INDEX outbox_ix1 ON outbox (occurred_at) WHERE published_at IS NULL;

-- Idempotent consumer: one row per consumed event
CREATE TABLE processed_events (
    event_id     uuid        NOT NULL PRIMARY KEY,
    event_type   text        NOT NULL,
    processed_at timestamptz NOT NULL DEFAULT now()
);

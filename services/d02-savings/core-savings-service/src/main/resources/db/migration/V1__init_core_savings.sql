-- MS-03 core-savings-service: schema of the outbound adapters (KAN-135).
-- Event store (append-only) + CQRS projection + holds + control ledger + messaging support tables.

-- CQRS projection of the account (write/read model). Invariants of RNF-03-06 are repeated as CHECKs.
CREATE TABLE savings_accounts (
    account_id      UUID PRIMARY KEY,
    member_id       UUID        NOT NULL,
    balance_cents   BIGINT      NOT NULL DEFAULT 0,
    held_cents      BIGINT      NOT NULL DEFAULT 0,
    available_cents BIGINT      NOT NULL DEFAULT 0,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    version         INTEGER     NOT NULL DEFAULT 0,
    opened_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_savings_accounts_member UNIQUE (member_id),
    CONSTRAINT ck_savings_accounts_balance_non_negative CHECK (balance_cents >= 0),
    CONSTRAINT ck_savings_accounts_held_non_negative CHECK (held_cents >= 0),
    CONSTRAINT ck_savings_accounts_available CHECK (available_cents = balance_cents - held_cents),
    CONSTRAINT ck_savings_accounts_status CHECK (status IN ('PENDING', 'ACTIVE', 'FROZEN', 'CLOSED'))
);

-- Append-only event stream. No foreign key to savings_accounts: the first event is stored before the projection.
CREATE TABLE savings_account_events (
    event_id        UUID PRIMARY KEY,
    account_id      UUID         NOT NULL,
    sequence_number BIGINT       NOT NULL,
    event_type      VARCHAR(50)  NOT NULL,
    payload_json    JSONB        NOT NULL,
    occurred_at     TIMESTAMPTZ  NOT NULL,
    business_date   DATE         NOT NULL,
    correlation_id  VARCHAR(100) NOT NULL,
    CONSTRAINT uq_savings_account_events_sequence UNIQUE (account_id, sequence_number),
    CONSTRAINT ck_savings_account_events_sequence CHECK (sequence_number >= 1)
);

-- Covering index of the statement query: (account_id, occurred_at, sequence_number) (p95 <= 300 ms).
CREATE INDEX idx_savings_account_events_statement
    ON savings_account_events (account_id, occurred_at, sequence_number);

-- RNF-03-04: the stream can only grow. UPDATE, DELETE and TRUNCATE are rejected by the database itself.
CREATE FUNCTION reject_event_store_mutation() RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'savings_account_events is append-only: % is not allowed', TG_OP
        USING ERRCODE = 'restrict_violation';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_savings_account_events_immutable
    BEFORE UPDATE OR DELETE ON savings_account_events
    FOR EACH ROW EXECUTE FUNCTION reject_event_store_mutation();

CREATE TRIGGER trg_savings_account_events_no_truncate
    BEFORE TRUNCATE ON savings_account_events
    FOR EACH STATEMENT EXECUTE FUNCTION reject_event_store_mutation();

-- Active and released holds (disbursement and collateral).
CREATE TABLE account_holds (
    hold_id      UUID PRIMARY KEY,
    account_id   UUID        NOT NULL,
    hold_type    VARCHAR(20) NOT NULL,
    loan_id      UUID        NULL,
    amount_cents BIGINT      NOT NULL,
    status       VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    expires_at   TIMESTAMPTZ NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    released_at  TIMESTAMPTZ NULL,
    CONSTRAINT ck_account_holds_type CHECK (hold_type IN ('DISBURSEMENT', 'COLLATERAL')),
    CONSTRAINT ck_account_holds_status CHECK (status IN ('ACTIVE', 'RELEASED')),
    CONSTRAINT ck_account_holds_amount CHECK (amount_cents > 0)
);

CREATE INDEX idx_account_holds_account_status ON account_holds (account_id, status);
CREATE INDEX idx_account_holds_loan ON account_holds (loan_id) WHERE loan_id IS NOT NULL;

-- Single-row ledger control for the atomic N-03 cap (ADR-010). Always read with SELECT ... FOR UPDATE.
CREATE TABLE total_deposits_control (
    id          INTEGER PRIMARY KEY,
    total_cents BIGINT      NOT NULL DEFAULT 0,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_total_deposits_control_single_row CHECK (id = 1),
    CONSTRAINT ck_total_deposits_control_non_negative CHECK (total_cents >= 0)
);

INSERT INTO total_deposits_control (id, total_cents) VALUES (1, 0);

-- Idempotency records (ADR-023). The expiry index serves the 7-day cleanup.
CREATE TABLE idempotency_records (
    idempotency_key     VARCHAR(100) PRIMARY KEY,
    member_id           VARCHAR(100) NOT NULL,
    response_type       VARCHAR(50)  NOT NULL,
    serialized_response TEXT         NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    expires_at          TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_idempotency_records_expires_at ON idempotency_records (expires_at);

-- Consumed events (deduplication of Kafka and RabbitMQ deliveries).
CREATE TABLE processed_events (
    event_id     VARCHAR(100) PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Transactional outbox (ADR-001). payload_json is the CloudEvent "data"; the relay builds the envelope.
CREATE TABLE outbox_events (
    event_id       UUID PRIMARY KEY,
    event_type     VARCHAR(50)  NOT NULL,
    topic          VARCHAR(100) NOT NULL,
    event_key      VARCHAR(100) NOT NULL,
    payload_json   JSONB        NOT NULL,
    correlation_id VARCHAR(100) NOT NULL,
    traceparent    VARCHAR(64)  NULL,
    status         VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    occurred_at    TIMESTAMPTZ  NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    published_at   TIMESTAMPTZ  NULL,
    CONSTRAINT ck_outbox_events_status CHECK (status IN ('PENDING', 'PUBLISHED'))
);

-- Partial index: the relay only reads rows that are still pending, oldest first.
CREATE INDEX idx_outbox_events_pending ON outbox_events (created_at, event_id) WHERE status = 'PENDING';

-- Local replica of the eligibility of MS-01 (ADR-002).
CREATE TABLE member_eligibility_replica (
    member_id         UUID PRIMARY KEY,
    can_transact      BOOLEAN     NOT NULL,
    version           INTEGER     NOT NULL DEFAULT 0,
    last_heartbeat_at TIMESTAMPTZ NOT NULL
);

-- Liveness of the whole eligibility stream (EligibilityHeartbeat carries no member), single row.
CREATE TABLE eligibility_heartbeat (
    id                INTEGER PRIMARY KEY,
    watermark         TIMESTAMPTZ NOT NULL,
    last_heartbeat_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_eligibility_heartbeat_single_row CHECK (id = 1)
);

-- Daily closing balances, cut at 23:59:59.999 America/Guayaquil (ADR-067).
CREATE TABLE closing_balance_snapshots (
    account_id    UUID        NOT NULL,
    business_date DATE        NOT NULL,
    balance_cents BIGINT      NOT NULL,
    held_cents    BIGINT      NOT NULL DEFAULT 0,
    currency_code CHAR(3)     NOT NULL DEFAULT 'USD',
    closed_at     TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (account_id, business_date)
);

-- Versioned regulatory parameters (single row; N-03 cap, N-04 RESU threshold).
CREATE TABLE regulatory_parameters (
    id                                   INTEGER PRIMARY KEY,
    version                              VARCHAR(50)   NOT NULL,
    resu_threshold_cents                 BIGINT        NOT NULL,
    deposit_cap_pct                      NUMERIC(5, 2) NOT NULL,
    deposit_cap_floor_cents              BIGINT        NOT NULL,
    min_balance_cents                    BIGINT        NOT NULL,
    retention_days                       INTEGER       NOT NULL,
    eligibility_freshness_window_minutes INTEGER       NOT NULL,
    updated_at                           TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_regulatory_parameters_single_row CHECK (id = 1)
);

INSERT INTO regulatory_parameters (
    id, version, resu_threshold_cents, deposit_cap_pct, deposit_cap_floor_cents,
    min_balance_cents, retention_days, eligibility_freshness_window_minutes)
-- Placeholders until the regulator's figures are loaded: the N-03 cap only applies once the total reaches the floor.
VALUES (1, '1.0', 10000000000, 5.00, 1000000000, 0, 120, 5);

-- Revoked sessions (ADR-083). Rows live as long as the token they revoke.
CREATE TABLE revoked_sessions (
    session_id VARCHAR(100) PRIMARY KEY,
    revoked_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_revoked_sessions_expires_at ON revoked_sessions (expires_at);

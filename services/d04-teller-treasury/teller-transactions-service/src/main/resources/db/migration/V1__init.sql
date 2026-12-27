-- teller_transactions: tables of MS-08 (KAN-16 data model). Money is integer cents.

CREATE TABLE session_replica (
    session_id uuid        NOT NULL PRIMARY KEY,
    teller_sub text        NOT NULL,
    station_id text        NOT NULL,
    opening_cash_cents bigint NOT NULL CHECK (opening_cash_cents >= 0),
    status     text        NOT NULL CHECK (status IN ('OPEN','CLOSED')),
    opened_at  timestamptz NOT NULL,
    closed_at  timestamptz
);
COMMENT ON TABLE session_replica IS 'Local replica of till sessions (SessionOpened, SessionClosed)';

CREATE TABLE folio_counters (
    financial_year integer NOT NULL PRIMARY KEY,
    next_value     bigint  NOT NULL CHECK (next_value > 0)
);
COMMENT ON TABLE folio_counters IS 'Gap-free folios per financial year (RF-08-15, pattern of ADR-007)';

CREATE TABLE transactions (
    transaction_id          uuid        NOT NULL PRIMARY KEY,
    idempotency_key         uuid        NOT NULL UNIQUE,
    folio                   text        UNIQUE,
    session_id              uuid        NOT NULL REFERENCES session_replica (session_id),
    station_id              text        NOT NULL,
    teller_sub              text        NOT NULL,
    member_id               uuid        NOT NULL,
    kind                    text        NOT NULL CHECK (kind IN ('OPERATION','REVERSAL')),
    direction               text        NOT NULL CHECK (direction IN ('IN','OUT')),
    total_cents             bigint      NOT NULL CHECK (total_cents > 0),
    status                  text        NOT NULL CHECK (status IN ('PENDING','COMPLETED','UNRESOLVED','FAILED','REVERSED')),
    movement_id             uuid,
    reverses_transaction_id uuid        REFERENCES transactions (transaction_id),
    verification_hmac       bytea,
    withdrawal_attestation  text,
    business_date           date        NOT NULL,
    created_at              timestamptz NOT NULL DEFAULT now(),
    completed_at            timestamptz
);
COMMENT ON TABLE transactions IS 'Teller transactions; PENDING is the intent written before calling MS-03 (ADR-023)';
COMMENT ON COLUMN transactions.idempotency_key IS 'Sent to MS-03; the resolver retries with it';
COMMENT ON COLUMN transactions.folio IS 'Assigned once MS-03 recorded the movement';
COMMENT ON COLUMN transactions.total_cents IS '[member financial data]';
COMMENT ON COLUMN transactions.verification_hmac IS '[secret] Receipt verification code (RF-08-14)';
COMMENT ON COLUMN transactions.withdrawal_attestation IS 'Attestation when the member has no app (ADR-025)';
CREATE INDEX transactions_ix1 ON transactions (session_id);
CREATE INDEX transactions_ix2 ON transactions (status) WHERE status IN ('PENDING','UNRESOLVED');
CREATE INDEX transactions_ix3 ON transactions (member_id, created_at);
CREATE INDEX transactions_ix4 ON transactions (reverses_transaction_id);

CREATE TABLE transaction_items (
    item_id        uuid   NOT NULL PRIMARY KEY,
    transaction_id uuid   NOT NULL REFERENCES transactions (transaction_id),
    purpose        text   NOT NULL CHECK (purpose IN ('SAVINGS_DEPOSIT','SAVINGS_WITHDRAWAL','ORDINARY_CONTRIBUTION','EXTRAORDINARY_CONTRIBUTION','LOAN_INSTALMENT','LOAN_PAYOFF')),
    amount_cents   bigint NOT NULL CHECK (amount_cents > 0),
    loan_id        uuid,
    CONSTRAINT transaction_items_ck1 CHECK ((purpose IN ('LOAN_INSTALMENT','LOAN_PAYOFF')) = (loan_id IS NOT NULL))
);
COMMENT ON TABLE transaction_items IS 'Items of a combined operation; their sum equals the total (RF-08-08)';
COMMENT ON COLUMN transaction_items.item_id IS 'paymentId of contribution and loan payments';
COMMENT ON COLUMN transaction_items.amount_cents IS '[member financial data]';
CREATE INDEX transaction_items_ix1 ON transaction_items (transaction_id);

CREATE TABLE resolver_attempts (
    transaction_id uuid        NOT NULL REFERENCES transactions (transaction_id),
    attempt        integer     NOT NULL,
    outcome        text        NOT NULL CHECK (outcome IN ('RECORDED','REJECTED','NO_ANSWER')),
    attempted_at   timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (transaction_id, attempt)
);
COMMENT ON TABLE resolver_attempts IS 'Retries of uncertain operations (RF-08-05)';

CREATE TABLE reversals (
    reversal_id       uuid        NOT NULL PRIMARY KEY,
    transaction_id    uuid        NOT NULL UNIQUE REFERENCES transactions (transaction_id),
    reason            text        NOT NULL,
    requested_by_sub  text        NOT NULL,
    authorized_by_sub text        CHECK (authorized_by_sub IS NULL OR authorized_by_sub <> requested_by_sub),
    status            text        NOT NULL CHECK (status IN ('REQUESTED','AUTHORIZED','IN_PROGRESS','COMPLETED','FAILED')),
    failed_step       text,
    requested_at      timestamptz NOT NULL DEFAULT now(),
    authorized_at     timestamptz,
    completed_at      timestamptz
);
COMMENT ON TABLE reversals IS 'Reversal saga with second authorization (RF-08-10 to RF-08-12)';
COMMENT ON COLUMN reversals.reason IS '[personal data] Mandatory reason; free text';

CREATE TABLE reversal_steps (
    reversal_id uuid        NOT NULL REFERENCES reversals (reversal_id),
    step        text        NOT NULL CHECK (step IN ('SAVINGS_MOVEMENT','CONTRIBUTION_PAYMENT','LOAN_PAYMENT')),
    status      text        NOT NULL CHECK (status IN ('PENDING','DONE','FAILED')),
    updated_at  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (reversal_id, step)
);
COMMENT ON TABLE reversal_steps IS 'Compensations and their replies';

CREATE TABLE outbox (
    event_id     uuid        NOT NULL PRIMARY KEY,
    topic        text        NOT NULL,
    event_key    text        NOT NULL,
    event_type   text        NOT NULL,
    payload      jsonb       NOT NULL,
    occurred_at  timestamptz NOT NULL DEFAULT now(),
    published_at timestamptz
);
COMMENT ON TABLE outbox IS 'Transactional outbox, relayed to Kafka every ~200 ms with SKIP LOCKED (ADR-045)';
COMMENT ON COLUMN outbox.event_id IS 'CloudEvents id (UUIDv7)';
COMMENT ON COLUMN outbox.topic IS 'Kafka topic';
COMMENT ON COLUMN outbox.event_key IS 'Kafka key (aggregate identifier)';
COMMENT ON COLUMN outbox.event_type IS 'CloudEvents type';
COMMENT ON COLUMN outbox.payload IS 'Whole CloudEvent (structured mode)';
COMMENT ON COLUMN outbox.published_at IS 'Set by the relay';
CREATE INDEX outbox_ix1 ON outbox (occurred_at) WHERE published_at IS NULL;

CREATE TABLE processed_events (
    event_id     uuid        NOT NULL PRIMARY KEY,
    event_type   text        NOT NULL,
    processed_at timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE processed_events IS 'Idempotent consumer: one row per consumed event or command (KAN-2 §7.3)';
COMMENT ON COLUMN processed_events.event_id IS 'CloudEvents id or command id';


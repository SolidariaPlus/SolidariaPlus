-- interest_contributions: rates, runs, accruals, dues and collections of MS-04. Money is integer cents.

CREATE TABLE interest_rates (
    product_code   VARCHAR(30)  NOT NULL,
    effective_from DATE         NOT NULL,
    annual_rate    NUMERIC(9,6) NOT NULL CHECK (annual_rate >= 0),
    set_at         TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (product_code, effective_from)
);

CREATE TABLE runs (
    run_id      UUID        PRIMARY KEY,
    run_type    VARCHAR(30) NOT NULL,
    run_key     VARCHAR(30) NOT NULL,
    status      VARCHAR(10) NOT NULL CHECK (status IN ('RUNNING', 'COMPLETED', 'FAILED')),
    checkpoint  UUID        NULL,
    processed   BIGINT      NOT NULL DEFAULT 0,
    failed      BIGINT      NOT NULL DEFAULT 0,
    started_at  TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ NULL,
    CONSTRAINT uq_runs_type_key UNIQUE (run_type, run_key)
);

CREATE TABLE daily_accruals (
    account_id            UUID          NOT NULL,
    accrual_date          DATE          NOT NULL,
    run_id                UUID          NOT NULL REFERENCES runs (run_id),
    closing_balance_cents BIGINT        NOT NULL CHECK (closing_balance_cents >= 0),
    accrued_cents         NUMERIC(18,6) NOT NULL CHECK (accrued_cents >= 0),
    PRIMARY KEY (account_id, accrual_date)
);
CREATE INDEX idx_daily_accruals_date ON daily_accruals (accrual_date, account_id);

CREATE TABLE monthly_credits (
    account_id   UUID       NOT NULL,
    period_month VARCHAR(7) NOT NULL,
    command_id   UUID       NOT NULL,
    run_id       UUID       NOT NULL REFERENCES runs (run_id),
    amount_cents BIGINT     NOT NULL CHECK (amount_cents > 0),
    PRIMARY KEY (account_id, period_month),
    CONSTRAINT uq_monthly_credits_command UNIQUE (command_id)
);

CREATE TABLE dues (
    due_id            UUID        PRIMARY KEY,
    member_id         UUID        NOT NULL,
    due_type          VARCHAR(15) NOT NULL CHECK (due_type IN ('ORDINARY', 'EXTRAORDINARY')),
    period            VARCHAR(30) NOT NULL,
    due_date          DATE        NOT NULL,
    amount_cents      BIGINT      NOT NULL CHECK (amount_cents > 0),
    outstanding_cents BIGINT      NOT NULL,
    minutes_number    VARCHAR(30) NULL,
    minutes_date      DATE        NULL,
    run_id            UUID        NOT NULL REFERENCES runs (run_id),
    CONSTRAINT uq_dues_member_type_period UNIQUE (member_id, due_type, period),
    CONSTRAINT ck_dues_outstanding CHECK (outstanding_cents BETWEEN 0 AND amount_cents),
    CONSTRAINT ck_dues_minutes CHECK (due_type = 'ORDINARY'
        OR (minutes_number IS NOT NULL AND minutes_date IS NOT NULL))
);
CREATE INDEX idx_dues_unpaid ON dues (due_date, member_id) WHERE outstanding_cents > 0;

CREATE TABLE contribution_payments (
    payment_id      UUID        PRIMARY KEY,
    transaction_id  UUID        NOT NULL,
    member_id       UUID        NOT NULL,
    amount_cents    BIGINT      NOT NULL CHECK (amount_cents > 0),
    unapplied_cents BIGINT      NOT NULL CHECK (unapplied_cents BETWEEN 0 AND amount_cents),
    received_at     TIMESTAMPTZ NOT NULL
);

CREATE TABLE due_settlements (
    payment_id   UUID        NOT NULL REFERENCES contribution_payments (payment_id),
    due_id       UUID        NOT NULL REFERENCES dues (due_id),
    amount_cents BIGINT      NOT NULL CHECK (amount_cents > 0),
    reversed_at  TIMESTAMPTZ NULL,
    PRIMARY KEY (payment_id, due_id)
);

CREATE TABLE arrears_status (
    member_id          UUID    PRIMARY KEY,
    overdue_dues_count INTEGER NOT NULL CHECK (overdue_dues_count >= 0),
    overdue_cents      BIGINT  NOT NULL CHECK (overdue_cents >= 0),
    since              DATE    NULL
);

-- Transactional outbox (ADR-001): payload is the CloudEvent data, the relay builds the envelope.
CREATE TABLE outbox (
    event_id     UUID         PRIMARY KEY,
    event_type   VARCHAR(100) NOT NULL,
    topic        VARCHAR(100) NOT NULL,
    event_key    VARCHAR(100) NOT NULL,
    payload      JSONB        NOT NULL,
    traceparent  VARCHAR(64)  NULL,
    status       VARCHAR(10)  NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PUBLISHED')),
    occurred_at  TIMESTAMPTZ  NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    published_at TIMESTAMPTZ  NULL
);
CREATE INDEX idx_outbox_pending ON outbox (created_at, event_id) WHERE status = 'PENDING';

CREATE TABLE processed_events (
    event_id     VARCHAR(100) PRIMARY KEY,
    processed_at TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

COMMENT ON COLUMN interest_rates.product_code IS 'Savings product';
COMMENT ON COLUMN interest_rates.effective_from IS 'First day the rate applies';
COMMENT ON COLUMN interest_rates.annual_rate IS 'Fraction per year: 0.036500 is 3.65 %';
COMMENT ON COLUMN interest_rates.set_at IS 'When the board set it';
COMMENT ON COLUMN runs.run_id IS 'Run identifier';
COMMENT ON COLUMN runs.run_type IS 'DAILY_ACCRUAL, MONTHLY_CREDIT, ORDINARY_DUES or EXTRAORDINARY_DUES';
COMMENT ON COLUMN runs.run_key IS 'Date, month, period or minutes number';
COMMENT ON COLUMN runs.status IS 'RUNNING, COMPLETED or FAILED';
COMMENT ON COLUMN runs.checkpoint IS 'Last account or member completed';
COMMENT ON COLUMN runs.processed IS 'Rows created';
COMMENT ON COLUMN runs.failed IS 'Failed attempts';
COMMENT ON COLUMN runs.started_at IS 'First start';
COMMENT ON COLUMN runs.finished_at IS 'End of the last attempt';
COMMENT ON COLUMN daily_accruals.account_id IS 'Savings account of MS-03';
COMMENT ON COLUMN daily_accruals.accrual_date IS 'Business date in America/Guayaquil';
COMMENT ON COLUMN daily_accruals.run_id IS 'Run that accrued it';
COMMENT ON COLUMN daily_accruals.closing_balance_cents IS 'Balance at the close of the date';
COMMENT ON COLUMN daily_accruals.accrued_cents IS 'Exact interest in cents, rounded only at the monthly credit';
COMMENT ON COLUMN monthly_credits.account_id IS 'Savings account of MS-03';
COMMENT ON COLUMN monthly_credits.period_month IS 'Month credited, YYYY-MM';
COMMENT ON COLUMN monthly_credits.command_id IS 'Command sent to MS-03, derived from account and month';
COMMENT ON COLUMN monthly_credits.run_id IS 'Run that credited it';
COMMENT ON COLUMN monthly_credits.amount_cents IS 'Accrued interest of the month, rounded half up';
COMMENT ON COLUMN dues.due_id IS 'Due identifier';
COMMENT ON COLUMN dues.member_id IS 'Member of MS-01';
COMMENT ON COLUMN dues.due_type IS 'ORDINARY or EXTRAORDINARY';
COMMENT ON COLUMN dues.period IS 'YYYY-MM, or the minutes number';
COMMENT ON COLUMN dues.due_date IS 'Day the due must be paid';
COMMENT ON COLUMN dues.amount_cents IS 'Amount of the due';
COMMENT ON COLUMN dues.outstanding_cents IS 'Amount still unpaid';
COMMENT ON COLUMN dues.minutes_number IS 'Assembly minutes that approved an extraordinary due';
COMMENT ON COLUMN dues.minutes_date IS 'Date of those minutes';
COMMENT ON COLUMN dues.run_id IS 'Run that issued it';
COMMENT ON COLUMN contribution_payments.payment_id IS 'Payment identifier of MS-08';
COMMENT ON COLUMN contribution_payments.transaction_id IS 'Teller transaction';
COMMENT ON COLUMN contribution_payments.member_id IS 'Member who paid';
COMMENT ON COLUMN contribution_payments.amount_cents IS 'Amount collected';
COMMENT ON COLUMN contribution_payments.unapplied_cents IS 'Part no due absorbed';
COMMENT ON COLUMN contribution_payments.received_at IS 'When the payment happened';
COMMENT ON COLUMN due_settlements.payment_id IS 'Payment applied';
COMMENT ON COLUMN due_settlements.due_id IS 'Due settled';
COMMENT ON COLUMN due_settlements.amount_cents IS 'Amount applied to the due';
COMMENT ON COLUMN due_settlements.reversed_at IS 'Set when the payment is reversed';
COMMENT ON COLUMN arrears_status.member_id IS 'Member of MS-01';
COMMENT ON COLUMN arrears_status.overdue_dues_count IS 'Dues past the grace period';
COMMENT ON COLUMN arrears_status.overdue_cents IS 'Their unpaid amount';
COMMENT ON COLUMN arrears_status.since IS 'First day in arrears, null when clear';
COMMENT ON COLUMN outbox.event_id IS 'CloudEvent id';
COMMENT ON COLUMN outbox.event_type IS 'CloudEvent type';
COMMENT ON COLUMN outbox.topic IS 'Kafka topic';
COMMENT ON COLUMN outbox.event_key IS 'Partition key';
COMMENT ON COLUMN outbox.payload IS 'CloudEvent data';
COMMENT ON COLUMN outbox.traceparent IS 'W3C trace of the change';
COMMENT ON COLUMN outbox.status IS 'PENDING or PUBLISHED';
COMMENT ON COLUMN outbox.occurred_at IS 'When the fact happened';
COMMENT ON COLUMN outbox.created_at IS 'When it was stored';
COMMENT ON COLUMN outbox.published_at IS 'When Kafka confirmed it';
COMMENT ON COLUMN processed_events.event_id IS 'CloudEvent id already consumed';
COMMENT ON COLUMN processed_events.processed_at IS 'When it was processed';

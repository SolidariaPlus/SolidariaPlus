-- V1__init.sql
-- Initial schema for member-management-service (MS-01)
-- Based on Data Model D-01 (KAN-15 §1.1, §1.3)

-- Extension for UUID generation
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- PostgreSQL 17 has no built-in UUIDv7 generator: timestamp in milliseconds over a random UUID.
CREATE OR REPLACE FUNCTION uuid_generate_v7() RETURNS uuid
LANGUAGE sql VOLATILE AS $$
    SELECT encode(set_bit(set_bit(overlay(uuid_send(gen_random_uuid())
        PLACING substring(int8send((extract(EPOCH FROM clock_timestamp()) * 1000)::bigint) FROM 3)
        FROM 1 FOR 6), 52, 1), 53, 1), 'hex')::uuid
$$;

-- Table: counters
-- Gap-free numbering for member_number, certificate_number, change_number (ADR-007)
CREATE TABLE counters (
    name VARCHAR(30) PRIMARY KEY,
    value BIGINT NOT NULL DEFAULT 0
);

-- Table: members
-- Member register and lifecycle (RF-01-01 to RF-01-07)
CREATE TABLE members (
    member_id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    member_number VARCHAR(10) NOT NULL UNIQUE,
    bond_type VARCHAR(50) NOT NULL CHECK (bond_type IN (
        'SAME_GUILD_OR_INSTITUTION',
        'COMMON_EMPLOYER',
        'FAMILY_GROUP',
        'NEIGHBOURHOOD',
        'OTHER_COOPERATIVE_MEMBERSHIP'
    )),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN (
        'PENDING',
        'ACTIVE',
        'SUSPENDED',
        'EXCLUDED',
        'WITHDRAWN'
    )),
    admission_date DATE,
    certificate_number INTEGER,
    registered_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    full_name_enc TEXT NOT NULL,
    identity_number_enc TEXT NOT NULL,
    identity_number_bidx VARCHAR(64) NOT NULL UNIQUE,
    phone_enc TEXT NOT NULL,
    email_enc TEXT NOT NULL,
    address_enc TEXT NOT NULL,
    version INTEGER NOT NULL DEFAULT 0
);

COMMENT ON TABLE members IS 'Member register and lifecycle (RF-01-01 to RF-01-07)';
COMMENT ON COLUMN members.member_id IS 'PK member_id';
COMMENT ON COLUMN members.member_number IS 'UQ member_number';
COMMENT ON COLUMN members.identity_number_bidx IS 'Blind index for identity number';
COMMENT ON COLUMN members.certificate_number IS 'Certificate number from counters';
COMMENT ON COLUMN members.full_name_enc IS 'Personal data - encrypted';
COMMENT ON COLUMN members.identity_number_enc IS 'Personal data - encrypted';
COMMENT ON COLUMN members.identity_number_bidx IS 'Personal data - blind index';
COMMENT ON COLUMN members.phone_enc IS 'Personal data - encrypted';
COMMENT ON COLUMN members.email_enc IS 'Personal data - encrypted';
COMMENT ON COLUMN members.address_enc IS 'Personal data - encrypted';

-- Table: member_status_changes
-- Status-change records, numbered without gaps (RF-01-13)
CREATE TABLE member_status_changes (
    change_number BIGINT PRIMARY KEY,
    member_id UUID NOT NULL REFERENCES members(member_id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL CHECK (status IN (
        'PENDING',
        'ACTIVE',
        'SUSPENDED',
        'EXCLUDED',
        'WITHDRAWN'
    )),
    reason VARCHAR(500) NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE member_status_changes IS 'Status-change records, numbered without gaps (RF-01-13)';
COMMENT ON COLUMN member_status_changes.change_number IS 'PK change_number';
COMMENT ON COLUMN member_status_changes.member_id IS 'FK member_id -> members';
COMMENT ON COLUMN member_status_changes.reason IS 'Personal data - reason for status change';

-- Table: eligibility
-- Current eligibility, the source of EligibilityChanged (RF-01-08)
CREATE TABLE eligibility (
    member_id UUID PRIMARY KEY REFERENCES members(member_id) ON DELETE CASCADE,
    version INTEGER NOT NULL DEFAULT 1,
    can_transact BOOLEAN NOT NULL DEFAULT FALSE,
    can_apply_for_credit BOOLEAN NOT NULL DEFAULT FALSE,
    can_vote BOOLEAN NOT NULL DEFAULT FALSE,
    effective_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE eligibility IS 'Current eligibility, the source of EligibilityChanged (RF-01-08)';
COMMENT ON COLUMN eligibility.member_id IS 'PK member_id, FK -> members';
COMMENT ON COLUMN eligibility.version IS 'Monotonically increasing version; source of EligibilityChanged (ADR-001)';

-- Table: eligibility_restrictions
-- Active restrictions limiting eligibility
CREATE TABLE eligibility_restrictions (
    member_id UUID NOT NULL REFERENCES members(member_id) ON DELETE CASCADE,
    restriction VARCHAR(30) NOT NULL CHECK (restriction IN (
        'PENDING',
        'SUSPENDED',
        'EXCLUDED',
        'WITHDRAWN',
        'CONTRIBUTION_ARREARS',
        'CREDIT_DELINQUENCY',
        'SETTLEMENT_IN_PROGRESS'
    )),
    PRIMARY KEY (member_id, restriction)
);

COMMENT ON TABLE eligibility_restrictions IS 'Active restrictions limiting eligibility (RF-01-08)';

-- Table: settlements
-- Withdrawal settlement with dual control (RF-01-14, RF-01-15)
CREATE TABLE settlements (
    settlement_id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    member_id UUID NOT NULL REFERENCES members(member_id) ON DELETE CASCADE,
    position_cents BIGINT NOT NULL,
    obligations_cents BIGINT NOT NULL,
    net_cents BIGINT NOT NULL,
    requested_by_sub UUID NOT NULL,
    authorized_by_sub UUID,
    requested_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    authorized_at TIMESTAMPTZ,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING_AUTHORIZATION' CHECK (status IN (
        'PENDING_AUTHORIZATION',
        'AUTHORIZED',
        'COMPLETED',
        'CANCELLED'
    )),
    CHECK (authorized_by_sub IS NULL OR authorized_by_sub <> requested_by_sub),
    CHECK (obligations_cents <= position_cents)
);

COMMENT ON TABLE settlements IS 'Withdrawal settlement with dual control (RF-01-14, RF-01-15)';
COMMENT ON COLUMN settlements.position_cents IS 'Financial data - position in cents';
COMMENT ON COLUMN settlements.obligations_cents IS 'Financial data - obligations in cents';
COMMENT ON COLUMN settlements.net_cents IS 'Financial data - net amount in cents';

-- Table: contact_changes
-- Every change of contact details, without the values (RF-01-11)
CREATE TABLE contact_changes (
    change_id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    member_id UUID NOT NULL REFERENCES members(member_id) ON DELETE CASCADE,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE contact_changes IS 'Every change of contact details, without the values (RF-01-11)';
COMMENT ON COLUMN contact_changes.change_id IS 'PK change_id';
COMMENT ON COLUMN contact_changes.member_id IS 'FK member_id -> members';

-- Table: restricted_lists
-- Restricted lists uploaded by the Compliance delegate (ADR-081)
CREATE TABLE restricted_lists (
    list_id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    name VARCHAR(255) NOT NULL,
    description VARCHAR(1000),
    s3_key VARCHAR(500) NOT NULL,
    uploaded_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    uploaded_by_sub UUID NOT NULL
);

COMMENT ON TABLE restricted_lists IS 'Restricted lists uploaded by the Compliance delegate (ADR-081); content in S3, encrypted';

-- Table: screening_matches
-- Matches reported to MS-14 (RF-01-18)
CREATE TABLE screening_matches (
    match_id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    list_id UUID NOT NULL REFERENCES restricted_lists(list_id) ON DELETE CASCADE,
    member_id UUID NOT NULL REFERENCES members(member_id) ON DELETE CASCADE,
    screening_run_id UUID NOT NULL,
    list_entry_ref VARCHAR(255) NOT NULL,
    match_type VARCHAR(30) NOT NULL CHECK (match_type IN (
        'IDENTITY_NUMBER',
        'NAME_SIMILARITY'
    )),
    score DOUBLE PRECISION NOT NULL CHECK (score >= 0.0 AND score <= 1.0),
    detected_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (list_id, member_id, list_entry_ref)
);

COMMENT ON TABLE screening_matches IS 'Matches reported to MS-14 (RF-01-18)';
COMMENT ON COLUMN screening_matches.match_id IS 'PK match_id';
COMMENT ON COLUMN screening_matches.list_id IS 'FK list_id -> restricted_lists';
COMMENT ON COLUMN screening_matches.member_id IS 'FK member_id -> members';

-- Technical tables for event-driven architecture

-- Table: outbox
-- Transactional outbox for reliable event publishing (ADR-001, ADR-049)
CREATE TABLE outbox (
    event_id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    event_type VARCHAR(100) NOT NULL,
    payload TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    published_at TIMESTAMPTZ
);

COMMENT ON TABLE outbox IS 'Transactional outbox for reliable event publishing (ADR-001)';
CREATE INDEX idx_outbox_unpublished ON outbox(created_at) WHERE published_at IS NULL;

-- Table: processed_events
-- Idempotency store for consumed events (ADR-049)
CREATE TABLE processed_events (
    event_id UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE processed_events IS 'Idempotency store for consumed events (ADR-049)';

-- Table: idempotency_keys
-- Idempotency keys for commands (KAN-2 §7.3)
CREATE TABLE idempotency_keys (
    idempotency_key VARCHAR(36) PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE idempotency_keys IS 'Idempotency keys for commands (KAN-2 §7.3)';

-- Initial counter values
INSERT INTO counters (name, value) VALUES 
    ('MEMBER_NUMBER', 0),
    ('CERTIFICATE_NUMBER', 0),
    ('STATUS_CHANGE_NUMBER', 0)
ON CONFLICT (name) DO NOTHING;
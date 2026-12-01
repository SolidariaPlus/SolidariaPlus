-- Columns required by the member lifecycle (KAN-65).
ALTER TABLE members ADD COLUMN bond_certified_at TIMESTAMPTZ;
COMMENT ON COLUMN members.bond_certified_at IS 'When BondCertified of MS-02 was consumed; required to admit';

ALTER TABLE members ADD CONSTRAINT members_certificate_number_key UNIQUE (certificate_number);

ALTER TABLE outbox ADD COLUMN event_key VARCHAR(100) NOT NULL DEFAULT '';
COMMENT ON COLUMN outbox.event_key IS 'Kafka key of the event';
-- Rows written before this migration are not CloudEvents and are not published.
UPDATE outbox SET published_at = now() WHERE published_at IS NULL;

ALTER TABLE outbox ALTER COLUMN event_key DROP DEFAULT;

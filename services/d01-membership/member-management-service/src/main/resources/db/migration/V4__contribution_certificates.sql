-- Issued contribution certificates (RF-01-12, KAN-67). The document is a private S3 object.
CREATE TABLE contribution_certificates (
    member_id UUID PRIMARY KEY REFERENCES members(member_id) ON DELETE CASCADE,
    certificate_number INTEGER NOT NULL,
    object_key VARCHAR(500) NOT NULL UNIQUE,
    issued_on DATE NOT NULL,
    generated_at TIMESTAMPTZ NOT NULL
);

COMMENT ON TABLE contribution_certificates IS 'Issued contribution certificates; the PDF is in S3 (RF-01-12)';
COMMENT ON COLUMN contribution_certificates.object_key IS 'S3 key; holds identifiers only, never personal data';

-- The outbox now also carries AuditRecord, which goes to another topic.
ALTER TABLE outbox ADD COLUMN topic VARCHAR(100) NOT NULL DEFAULT 'member-management.events';
COMMENT ON COLUMN outbox.topic IS 'Kafka topic of the event';

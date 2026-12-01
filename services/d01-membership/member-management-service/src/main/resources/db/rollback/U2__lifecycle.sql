-- The rows that V2 marked as published are not restored.
ALTER TABLE outbox DROP COLUMN event_key;
ALTER TABLE members DROP CONSTRAINT members_certificate_number_key;
ALTER TABLE members DROP COLUMN bond_certified_at;

-- Destroys every member record: only for test environments, or after a verified backup.
DROP TABLE idempotency_keys;
DROP TABLE processed_events;
DROP TABLE outbox;
DROP TABLE screening_matches;
DROP TABLE restricted_lists;
DROP TABLE contact_changes;
DROP TABLE settlements;
DROP TABLE eligibility_restrictions;
DROP TABLE eligibility;
DROP TABLE member_status_changes;
DROP TABLE members;
DROP TABLE counters;
DROP FUNCTION uuid_generate_v7();
DROP EXTENSION IF EXISTS "uuid-ossp";

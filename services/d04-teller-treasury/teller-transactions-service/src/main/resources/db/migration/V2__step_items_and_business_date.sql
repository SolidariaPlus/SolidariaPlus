-- A step waits for one reply per reversed item (contributions and loan payments).
ALTER TABLE reversal_steps
    ADD COLUMN item_id uuid NOT NULL REFERENCES transaction_items (item_id),
    DROP CONSTRAINT reversal_steps_pkey,
    ADD PRIMARY KEY (reversal_id, step, item_id);
COMMENT ON COLUMN reversal_steps.item_id IS 'Reversed item of the original transaction';

-- MS-09 sends the business date of each session.
ALTER TABLE session_replica ADD COLUMN business_date date;
UPDATE session_replica SET business_date = (opened_at AT TIME ZONE 'UTC')::date;
ALTER TABLE session_replica ALTER COLUMN business_date SET NOT NULL;
COMMENT ON COLUMN session_replica.business_date IS 'Business date of SessionOpened';

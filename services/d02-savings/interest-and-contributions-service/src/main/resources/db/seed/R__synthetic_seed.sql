-- Synthetic data for local and QA only: 119 rows in the 10 business tables. Runs are completed and events published,
-- so no job or relay acts on them again. Members are inactive replicas: they can be queried but receive no new dues.

INSERT INTO interest_rates (product_code, effective_from, annual_rate, set_at) VALUES
    ('SAVINGS', DATE '2025-01-01', 0.030000, TIMESTAMPTZ '2024-12-15 15:00:00Z'),
    ('SAVINGS', DATE '2025-07-01', 0.035000, TIMESTAMPTZ '2025-06-15 15:00:00Z'),
    ('SAVINGS', DATE '2025-11-01', 0.036500, TIMESTAMPTZ '2025-10-15 15:00:00Z')
ON CONFLICT DO NOTHING;

-- 16 runs: 10 daily accruals, 2 monthly credits, 3 ordinary issues and 1 extraordinary issue
INSERT INTO runs (run_id, run_type, run_key, status, processed, started_at, finished_at)
SELECT format('10000000-0000-4000-8000-%s', lpad(row_number() OVER (ORDER BY run_type, run_key)::text, 12, '0'))::uuid,
       run_type, run_key, 'COMPLETED', 4, TIMESTAMPTZ '2026-01-01 06:00:00Z', TIMESTAMPTZ '2026-01-01 06:01:00Z'
FROM (
    SELECT 'DAILY_ACCRUAL' AS run_type, to_char(day, 'YYYY-MM-DD') AS run_key
    FROM generate_series(DATE '2025-11-26', DATE '2025-11-30', INTERVAL '1 day') AS day
    UNION ALL
    SELECT 'DAILY_ACCRUAL', to_char(day, 'YYYY-MM-DD')
    FROM generate_series(DATE '2025-12-27', DATE '2025-12-31', INTERVAL '1 day') AS day
    UNION ALL VALUES
        ('MONTHLY_CREDIT', '2025-11'), ('MONTHLY_CREDIT', '2025-12'),
        ('ORDINARY_DUES', '2025-11'), ('ORDINARY_DUES', '2025-12'), ('ORDINARY_DUES', '2026-01'),
        ('EXTRAORDINARY_DUES', 'ASM-2026/001')
) AS source
ON CONFLICT DO NOTHING;

-- 40 accruals: account n holds n x 1,000.00 and accrues n x 10 cents a day at 3.65 % over 365
INSERT INTO daily_accruals (account_id, accrual_date, run_id, closing_balance_cents, accrued_cents)
SELECT format('20000000-0000-4000-8000-00000000000%s', n)::uuid, r.run_key::date, r.run_id, n * 100000, n * 10
FROM runs r CROSS JOIN generate_series(1, 4) AS n
WHERE r.run_type = 'DAILY_ACCRUAL'
ON CONFLICT DO NOTHING;

-- 8 credits that reconcile with the accruals: 5 days a month
INSERT INTO monthly_credits (account_id, period_month, command_id, run_id, amount_cents)
SELECT a.account_id, r.run_key, md5(a.account_id::text || r.run_key)::uuid, r.run_id, sum(a.accrued_cents)::bigint
FROM daily_accruals a
JOIN runs r ON r.run_type = 'MONTHLY_CREDIT' AND r.run_key = to_char(a.accrual_date, 'YYYY-MM')
WHERE a.account_id::text LIKE '20000000-%'
GROUP BY a.account_id, r.run_key, r.run_id
ON CONFLICT DO NOTHING;

-- 16 dues: November and December paid, January and the extraordinary one unpaid
INSERT INTO dues (due_id, member_id, due_type, period, due_date, amount_cents, outstanding_cents,
                  minutes_number, minutes_date, run_id)
SELECT md5(n::text || r.run_type || r.run_key)::uuid,
       format('30000000-0000-4000-8000-00000000000%s', n)::uuid,
       CASE r.run_type WHEN 'ORDINARY_DUES' THEN 'ORDINARY' ELSE 'EXTRAORDINARY' END,
       r.run_key,
       CASE r.run_type WHEN 'ORDINARY_DUES' THEN (r.run_key || '-15')::date ELSE DATE '2026-02-15' END,
       CASE r.run_type WHEN 'ORDINARY_DUES' THEN 500 ELSE 1000 END,
       CASE WHEN r.run_key IN ('2025-11', '2025-12') THEN 0
            WHEN r.run_type = 'ORDINARY_DUES' THEN 500 ELSE 1000 END,
       CASE r.run_type WHEN 'ORDINARY_DUES' THEN NULL ELSE r.run_key END,
       CASE r.run_type WHEN 'ORDINARY_DUES' THEN NULL ELSE DATE '2026-01-10' END,
       r.run_id
FROM runs r CROSS JOIN generate_series(1, 4) AS n
WHERE r.run_type IN ('ORDINARY_DUES', 'EXTRAORDINARY_DUES')
ON CONFLICT DO NOTHING;

-- 8 payments and their 8 settlements
INSERT INTO contribution_payments (payment_id, transaction_id, member_id, amount_cents, unapplied_cents, received_at)
SELECT md5('payment' || due_id::text)::uuid, md5('transaction' || due_id::text)::uuid, member_id, 500, 0,
       (due_date::text || ' 15:00:00Z')::timestamptz
FROM dues WHERE period IN ('2025-11', '2025-12') AND member_id::text LIKE '30000000-%'
ON CONFLICT DO NOTHING;

INSERT INTO due_settlements (payment_id, due_id, amount_cents)
SELECT md5('payment' || due_id::text)::uuid, due_id, 500
FROM dues WHERE period IN ('2025-11', '2025-12') AND member_id::text LIKE '30000000-%'
ON CONFLICT DO NOTHING;

-- 4 members already in arrears, so the sweep publishes nothing for them
INSERT INTO arrears_status (member_id, overdue_dues_count, overdue_cents, since)
SELECT format('30000000-0000-4000-8000-00000000000%s', n)::uuid, 2, 1500, DATE '2026-01-21'
FROM generate_series(1, 4) AS n
ON CONFLICT DO NOTHING;

-- 8 published events and 8 consumed ones
INSERT INTO outbox (event_id, event_type, topic, event_key, payload, status, occurred_at, published_at)
SELECT md5('event' || n::text)::uuid, 'ec.solidariaplus.deposits.ArrearsCleared.v1',
       'interest-and-contributions.events', format('30000000-0000-4000-8000-00000000000%s', (n % 4) + 1),
       '{}'::jsonb, 'PUBLISHED', TIMESTAMPTZ '2025-12-15 15:00:00Z', TIMESTAMPTZ '2025-12-15 15:00:01Z'
FROM generate_series(1, 8) AS n
ON CONFLICT DO NOTHING;

INSERT INTO processed_events (event_id, processed_at)
SELECT 'synthetic-' || n, TIMESTAMPTZ '2025-12-15 15:00:00Z'
FROM generate_series(1, 8) AS n
ON CONFLICT DO NOTHING;

-- Outside the 10 tables: what the queries need to know these members
INSERT INTO member_replica (member_id, active, changed_at)
SELECT format('30000000-0000-4000-8000-00000000000%s', n)::uuid, FALSE, TIMESTAMPTZ '2025-12-31 15:00:00Z'
FROM generate_series(1, 4) AS n
ON CONFLICT DO NOTHING;

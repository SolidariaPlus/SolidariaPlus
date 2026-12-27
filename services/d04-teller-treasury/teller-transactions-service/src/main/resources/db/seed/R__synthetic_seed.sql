-- Synthetic seed of MS-08 (KAN-16), for the local and QA profiles only. Every row is invented.
-- Re-running it changes nothing: every INSERT ends with ON CONFLICT DO NOTHING.

INSERT INTO session_replica (session_id, teller_sub, station_id, opening_cash_cents, business_date, status, opened_at, closed_at) VALUES
    ('01a0f7a8-57c0-728d-a4c5-66948b8eb4ff', '01a0c40d-4880-7633-925c-062f8c6d730b', 'ST-01', 200000, '2026-10-01', 'CLOSED', '2026-10-01T13:30:00.000Z', '2026-10-01T18:05:00.000Z'),
    ('01a11bb4-dbc0-7787-bc43-e2988a23078f', '01a0c40d-4880-7633-925c-062f8c6d730b', 'ST-01', 200000, '2026-10-08', 'CLOSED', '2026-10-08T13:30:00.000Z', '2026-10-08T18:00:00.000Z'),
    ('01a15981-2bc0-758a-b1dd-c3fd842484f4', '01a0c40d-4880-7633-925c-062f8c6d730b', 'ST-01', 200000, '2026-10-20', 'CLOSED', '2026-10-20T13:30:00.000Z', '2026-10-20T18:10:00.000Z'),
    ('01a1abe6-ebc0-7a56-abe7-380791cc5edd', '01a0c40d-4880-7633-925c-062f8c6d730b', 'ST-01', 200000, '2026-11-05', 'CLOSED', '2026-11-05T13:30:00.000Z', '2026-11-05T18:00:00.000Z'),
    ('01a1d519-cbc0-7c3f-926d-37bcb4814bfd', '01a0c40d-4880-7633-925c-062f8c6d730b', 'ST-01', 200000, '2026-11-13', 'OPEN', '2026-11-13T13:30:00.000Z', NULL)
ON CONFLICT DO NOTHING;

INSERT INTO folio_counters (financial_year, next_value) VALUES
    (2026, 8)
ON CONFLICT DO NOTHING;

-- X8 is UNRESOLVED: MS-03 did not answer and the resolver keeps retrying (ADR-023)
INSERT INTO transactions (transaction_id, idempotency_key, folio, session_id, station_id, teller_sub, member_id, kind, direction, total_cents, status, movement_id, reverses_transaction_id, verification_hmac, withdrawal_attestation, business_date, created_at, completed_at) VALUES
    ('01a0f7d6-1e80-7b21-afa7-9d1c6bf9999c', '01a0f7d6-1e80-7c6b-9cb1-8e1baa3467cf', '001-000001', '01a0f7a8-57c0-728d-a4c5-66948b8eb4ff', 'ST-01', '01a0c40d-4880-7633-925c-062f8c6d730b', '01a0c40d-4880-707d-a8a4-fef90e013f3d', 'OPERATION', 'IN', 50500, 'COMPLETED', '01a0f7d6-1e80-7885-bf18-a4761dd86103', NULL, '\x01a0c40d48807930a6cb7475bc1dce2c01a0c40d48807930a6cb7475bc1dce2c', NULL, '2026-10-01', '2026-10-01T14:20:00.000Z', '2026-10-01T14:20:01.000Z'),
    ('01a0f7e9-5860-7b46-8c42-aa74b4ce6c02', '01a0f7e9-5860-737f-a3b5-104f36ccb7e4', '001-000002', '01a0f7a8-57c0-728d-a4c5-66948b8eb4ff', 'ST-01', '01a0c40d-4880-7633-925c-062f8c6d730b', '01a0c40d-4880-724d-9e77-23d2c5217bdd', 'OPERATION', 'IN', 30500, 'COMPLETED', '01a0f7e9-5860-7ade-880d-662b2be4e208', NULL, '\x01a0c40d488079f6aa56efd64eab15ce01a0c40d488079f6aa56efd64eab15ce', NULL, '2026-10-01', '2026-10-01T14:41:00.000Z', '2026-10-01T14:41:01.000Z'),
    ('01a0f7ff-5160-748f-8d5e-42dd72ebbf5a', '01a0f7ff-5160-7c7d-844a-45715ccde21b', '001-000003', '01a0f7a8-57c0-728d-a4c5-66948b8eb4ff', 'ST-01', '01a0c40d-4880-7633-925c-062f8c6d730b', '01a0c40d-4880-7c94-8192-122a153430b4', 'OPERATION', 'IN', 12000, 'COMPLETED', '01a0f7ff-5160-77b2-899c-12497ff30632', NULL, '\x01a0c40d488077509521ad7fda93272101a0c40d488077509521ad7fda932721', NULL, '2026-10-01', '2026-10-01T15:05:00.000Z', '2026-10-01T15:05:01.000Z'),
    ('01a11c59-a740-7e5d-823a-e633d7a7557d', '01a11c59-a740-76d3-ba0e-916a9c3d240a', '001-000004', '01a11bb4-dbc0-7787-bc43-e2988a23078f', 'ST-01', '01a0c40d-4880-7633-925c-062f8c6d730b', '01a0c40d-4880-724d-9e77-23d2c5217bdd', 'OPERATION', 'OUT', 100000, 'COMPLETED', '01a11c59-a740-74e9-aabc-09f129783395', NULL, '\x01a0c40d488076d3aceeee93422fd6e401a0c40d488076d3aceeee93422fd6e4', 'WITHDRAWAL_CODE', '2026-10-08', '2026-10-08T16:30:00.000Z', '2026-10-08T16:30:01.000Z'),
    ('01a159dc-b940-7cf8-9c17-da8b92b543b5', '01a159dc-b940-7588-9da7-6998c6ec9f64', '001-000005', '01a15981-2bc0-758a-b1dd-c3fd842484f4', 'ST-01', '01a0c40d-4880-7633-925c-062f8c6d730b', '01a0c40d-4880-707d-a8a4-fef90e013f3d', 'OPERATION', 'OUT', 5000, 'COMPLETED', '01a159dc-b940-7c77-ad96-78a87c31a339', NULL, '\x01a0c40d48807a4fa979bcab36b122c701a0c40d48807a4fa979bcab36b122c7', 'WITHDRAWAL_CODE', '2026-10-20', '2026-10-20T15:10:00.000Z', '2026-10-20T15:10:01.000Z'),
    ('01a1ac0b-8ac0-7ba0-8ae8-7166245275cd', '01a1ac0b-8ac0-7c2b-9644-da11de38aebe', '001-000006', '01a1abe6-ebc0-7a56-abe7-380791cc5edd', 'ST-01', '01a0c40d-4880-7633-925c-062f8c6d730b', '01a0c40d-4880-707d-a8a4-fef90e013f3d', 'OPERATION', 'IN', 500, 'COMPLETED', NULL, NULL, '\x01a0c40d48807a58b27f7b78c7838cbd01a0c40d48807a58b27f7b78c7838cbd', NULL, '2026-11-05', '2026-11-05T14:10:00.000Z', '2026-11-05T14:10:01.000Z'),
    ('01a1ac19-4660-7717-88bb-69b3ba4d23b1', '01a1ac19-4660-731b-8c55-8ece90fa69ef', '001-000007', '01a1abe6-ebc0-7a56-abe7-380791cc5edd', 'ST-01', '01a0c40d-4880-7633-925c-062f8c6d730b', '01a0c40d-4880-724d-9e77-23d2c5217bdd', 'OPERATION', 'IN', 11162, 'COMPLETED', NULL, NULL, '\x01a0c40d48807c9a832104de5a45c0b201a0c40d48807c9a832104de5a45c0b2', NULL, '2026-11-05', '2026-11-05T14:25:00.000Z', '2026-11-05T14:25:01.000Z'),
    ('01a1d539-d6e0-7faf-9df4-f16380dcc229', '01a1d539-d6e0-70f1-9e02-567293765d2e', NULL, '01a1d519-cbc0-7c3f-926d-37bcb4814bfd', 'ST-01', '01a0c40d-4880-7633-925c-062f8c6d730b', '01a0c40d-4880-7c94-8192-122a153430b4', 'OPERATION', 'IN', 2000, 'UNRESOLVED', NULL, NULL, NULL, NULL, '2026-11-13', '2026-11-13T14:05:00.000Z', NULL)
ON CONFLICT DO NOTHING;

INSERT INTO transaction_items (item_id, transaction_id, purpose, amount_cents, loan_id) VALUES
    ('01a0f7d6-1e80-7df4-afa3-1733b94eb48c', '01a0f7d6-1e80-7b21-afa7-9d1c6bf9999c', 'SAVINGS_DEPOSIT', 50000, NULL),
    ('01a0f7d6-1e80-7abd-b5e9-52e01e72b5e8', '01a0f7d6-1e80-7b21-afa7-9d1c6bf9999c', 'ORDINARY_CONTRIBUTION', 500, NULL),
    ('01a0f7e9-5860-71f8-bb7b-f95a50aaf5b5', '01a0f7e9-5860-7b46-8c42-aa74b4ce6c02', 'SAVINGS_DEPOSIT', 30000, NULL),
    ('01a0f7e9-5860-7955-aacd-8a8ad506be41', '01a0f7e9-5860-7b46-8c42-aa74b4ce6c02', 'ORDINARY_CONTRIBUTION', 500, NULL),
    ('01a0f7ff-5160-78de-8da8-2fbcabc4192d', '01a0f7ff-5160-748f-8d5e-42dd72ebbf5a', 'SAVINGS_DEPOSIT', 12000, NULL),
    ('01a11c59-a740-7724-84cf-7b950b44ecec', '01a11c59-a740-7e5d-823a-e633d7a7557d', 'SAVINGS_WITHDRAWAL', 100000, NULL),
    ('01a159dc-b940-7429-9d82-d78c1f6d208b', '01a159dc-b940-7cf8-9c17-da8b92b543b5', 'SAVINGS_WITHDRAWAL', 5000, NULL),
    ('01a1ac0b-8ac0-777d-8b46-e0b3f1321d5a', '01a1ac0b-8ac0-7ba0-8ae8-7166245275cd', 'ORDINARY_CONTRIBUTION', 500, NULL),
    ('01a1ac19-4660-7b61-a7c5-c4fd09a01194', '01a1ac19-4660-7717-88bb-69b3ba4d23b1', 'ORDINARY_CONTRIBUTION', 500, NULL),
    ('01a1ac19-4660-701c-adb8-82018a90124f', '01a1ac19-4660-7717-88bb-69b3ba4d23b1', 'LOAN_INSTALMENT', 10662, '01a0fd21-1980-787a-b81b-5762e3a2b27f'),
    ('01a1d539-d6e0-7552-972b-3ef4bc678715', '01a1d539-d6e0-7faf-9df4-f16380dcc229', 'SAVINGS_DEPOSIT', 2000, NULL)
ON CONFLICT DO NOTHING;

INSERT INTO resolver_attempts (transaction_id, attempt, outcome, attempted_at) VALUES
    ('01a1d539-d6e0-7faf-9df4-f16380dcc229', 1, 'NO_ANSWER', '2026-11-13T14:05:10.000Z'),
    ('01a1d539-d6e0-7faf-9df4-f16380dcc229', 2, 'NO_ANSWER', '2026-11-13T14:05:20.000Z'),
    ('01a1d539-d6e0-7faf-9df4-f16380dcc229', 3, 'NO_ANSWER', '2026-11-13T14:05:40.000Z')
ON CONFLICT DO NOTHING;

INSERT INTO outbox (event_id, topic, event_key, event_type, payload, occurred_at, published_at) VALUES
    ('01a0f7d6-1e80-79b6-9bd2-e93179e579b9', 'teller-transactions.events', '01a0c40d-4880-707d-a8a4-fef90e013f3d', 'ec.solidariaplus.cash.CashTransactionRecorded.v1', '{"specversion":"1.0","id":"01a0f7d6-1e80-79b6-9bd2-e93179e579b9","source":"/services/teller-transactions-service","type":"ec.solidariaplus.cash.CashTransactionRecorded.v1","time":"2026-10-01T14:20:00.000Z","datacontenttype":"application/json","subject":"01a0c40d-4880-707d-a8a4-fef90e013f3d","dataschema":"urn:solidariaplus:schema:cash:CashTransactionRecorded:v1","data":{"transactionId":"01a0f7d6-1e80-7b21-afa7-9d1c6bf9999c","folio":"001-000001","kind":"OPERATION","sessionId":"01a0f7a8-57c0-728d-a4c5-66948b8eb4ff","stationId":"ST-01","tellerSub":"01a0c40d-4880-7633-925c-062f8c6d730b","memberId":"01a0c40d-4880-707d-a8a4-fef90e013f3d","direction":"IN","totalCents":50500,"items":[{"itemId":"01a0f7d6-1e80-7df4-afa3-1733b94eb48c","purpose":"SAVINGS_DEPOSIT","amountCents":50000},{"itemId":"01a0f7d6-1e80-7abd-b5e9-52e01e72b5e8","purpose":"ORDINARY_CONTRIBUTION","amountCents":500}],"businessDate":"2026-10-01","recordedAt":"2026-10-01T14:20:00.000Z"}}', '2026-10-01T14:20:00.000Z', '2026-10-01T14:20:00.210Z')
ON CONFLICT DO NOTHING;

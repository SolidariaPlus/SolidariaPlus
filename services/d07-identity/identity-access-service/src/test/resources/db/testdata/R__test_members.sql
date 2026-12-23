-- Test data only: in every running environment member accounts come from MemberAdmitted of MS-01.

-- Members M1 to M4 of the synthetic universe, waiting for their activation code.
WITH member(sub, member_id, member_number) AS (
    VALUES ('01930000-0000-7000-8000-000000000101'::uuid, '01930000-0000-7000-8000-000000000201'::uuid, '1001'),
           ('01930000-0000-7000-8000-000000000102'::uuid, '01930000-0000-7000-8000-000000000202'::uuid, '1002'),
           ('01930000-0000-7000-8000-000000000103'::uuid, '01930000-0000-7000-8000-000000000203'::uuid, '1003'),
           ('01930000-0000-7000-8000-000000000104'::uuid, '01930000-0000-7000-8000-000000000204'::uuid, '1004')
),
new_subject AS (
    INSERT INTO subjects (sub, member_id)
    SELECT m.sub, m.member_id
    FROM member m
    WHERE NOT EXISTS (SELECT 1 FROM member_accounts a WHERE a.member_number = m.member_number)
    ON CONFLICT DO NOTHING
    RETURNING sub
)
INSERT INTO member_accounts (member_id, sub, member_number, status)
SELECT m.member_id, m.sub, m.member_number, 'PENDING_ACTIVATION'
FROM member m
JOIN new_subject n ON n.sub = m.sub
ON CONFLICT DO NOTHING;

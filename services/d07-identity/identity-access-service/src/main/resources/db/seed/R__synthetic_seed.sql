-- Synthetic seed of MS-17 (KAN-16 §9). Loaded only by the local and qa profiles, never in Production.
-- It holds staff only: member accounts are created from MemberAdmitted of MS-01. No credential is
-- stored: staff sign in against the directory and enrol their authenticator on the first sign-in. Every statement is idempotent and
-- keeps rows that already exist, such as a staff profile created by an earlier sign-in.

-- Six staff subjects; their accounts are in the synthetic directory (infra/ad/staff.csv, application-local.yml).
WITH staff(sub, directory_account, roles, functions) AS (
    VALUES ('01930000-0000-7000-8000-000000000001'::uuid, 'ana.prue01', ARRAY['TELLER'], ARRAY[]::text[]),
           ('01930000-0000-7000-8000-000000000002'::uuid, 'fernanda.prue19', ARRAY['BOARD'], ARRAY['PRESIDENT']),
           ('01930000-0000-7000-8000-000000000003'::uuid, 'esteban.fict20', ARRAY['BOARD'], ARRAY['COMPLIANCE']),
           ('01930000-0000-7000-8000-000000000004'::uuid, 'daniela.prue13', ARRAY['BOARD'], ARRAY[]::text[]),
           ('01930000-0000-7000-8000-000000000005'::uuid, 'isabel.ejem21', ARRAY['ACCOUNTANT'], ARRAY[]::text[]),
           ('01930000-0000-7000-8000-000000000006'::uuid, 'sebastian.fict26', ARRAY['EXTERNAL_CONSULTANT'], ARRAY[]::text[])
),
new_subject AS (
    INSERT INTO subjects (sub)
    SELECT s.sub
    FROM staff s
    WHERE NOT EXISTS (SELECT 1 FROM staff_profiles p WHERE p.directory_account = s.directory_account)
    ON CONFLICT DO NOTHING
    RETURNING sub
)
INSERT INTO staff_profiles (sub, directory_account, roles, functions)
SELECT s.sub, s.directory_account, s.roles, s.functions
FROM staff s
JOIN new_subject n ON n.sub = s.sub
ON CONFLICT DO NOTHING;

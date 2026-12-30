-- Synthetic data for local and QA only. Re-running it changes nothing.
INSERT INTO vaults (vault_id, name, balance_cents)
VALUES ('01a0e887-a980-7e26-bfeb-3b221ba8a662', 'Bóveda principal', 279562)
ON CONFLICT DO NOTHING;

INSERT INTO vault_movements
    (movement_id, vault_id, change_cents, balance_after_cents, reason, reference_id, business_date, recorded_at)
VALUES ('01a0f2d4-6180-7078-8b98-c71e262c29f6', '01a0e887-a980-7e26-bfeb-3b221ba8a662', 279562, 279562,
        'ADJUSTMENT_IN', '01a0f2d4-6180-772e-8b17-bc19492f1db5', '2026-09-30', '2026-09-30T15:00:00Z')
ON CONFLICT DO NOTHING;

-- Tahsilat aidat ya da burs bakiyesinden düşebilsin. Eski TAHSILAT satırları durur.

ALTER TABLE member_transactions DROP CONSTRAINT IF EXISTS member_transactions_type_check;

ALTER TABLE member_transactions
    ADD CONSTRAINT member_transactions_type_check
        CHECK (type IN (
            'BURS_TAHAKKUK',
            'AIDAT_TAHAKKUK',
            'TAHSILAT',
            'BURS_TAHSILAT',
            'AIDAT_TAHSILAT'
        ));

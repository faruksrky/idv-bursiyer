-- Bağışçı / üye carileri: taahhüt edilen burs adedi ve aylık aidat her ay otomatik
-- tahakkuk eder, tahsilatlar elle girilir ve bakiyeden düşer.

CREATE TABLE members (
    id                    BIGSERIAL PRIMARY KEY,
    full_name             VARCHAR(255)  NOT NULL,
    pledged_scholarships  INTEGER       NOT NULL DEFAULT 0 CHECK (pledged_scholarships >= 0),
    monthly_dues          NUMERIC(12,2) NOT NULL DEFAULT 0 CHECK (monthly_dues >= 0),
    follow_up_by          VARCHAR(100),
    -- Tahakkukun başlayacağı ay (ayın 1'i olarak tutulur)
    accrual_start         DATE          NOT NULL,
    active                BOOLEAN       NOT NULL DEFAULT TRUE,
    note                  TEXT,
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX ux_members_full_name ON members (UPPER(full_name));

CREATE TABLE member_transactions (
    id                BIGSERIAL PRIMARY KEY,
    member_id         BIGINT        NOT NULL REFERENCES members(id) ON DELETE CASCADE,
    -- BURS_TAHAKKUK, AIDAT_TAHAKKUK: borç (+) | TAHSILAT: alacak (-)
    type              VARCHAR(20)   NOT NULL CHECK (type IN ('BURS_TAHAKKUK', 'AIDAT_TAHAKKUK', 'TAHSILAT')),
    period_year       INTEGER,
    period_month      INTEGER CHECK (period_month BETWEEN 1 AND 12),
    transaction_date  DATE          NOT NULL,
    amount            NUMERIC(12,2) NOT NULL CHECK (amount > 0),
    description       VARCHAR(500),
    created_by        VARCHAR(255),
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

-- Aynı ay için aynı türde ikinci tahakkuk oluşmasın (iş tekrar çalışsa da güvenli).
CREATE UNIQUE INDEX ux_member_accrual_period
    ON member_transactions (member_id, type, period_year, period_month)
    WHERE type IN ('BURS_TAHAKKUK', 'AIDAT_TAHAKKUK');

CREATE INDEX idx_member_transactions_member ON member_transactions (member_id, transaction_date);

-- Burs tahakkuku hangi aylarda yapılır (varsayılan 9 ay: Ekim–Haziran). Aidat her ay tahakkuk eder.
-- Burs birim tutarı mevcut 'monthly_scholarship_amount' ayarından okunur.
INSERT INTO system_settings (setting_key, setting_value, description)
VALUES ('member_scholarship_months', '10,11,12,1,2,3,4,5,6',
        'Bağışçı carisi: burs tahakkuku yapılan aylar (virgülle). Aidat her ay tahakkuk eder.')
ON CONFLICT (setting_key) DO NOTHING;

-- Programlar kız veya erkek bursiyerlere ayrı yapılabilsin.
-- NULL: karma (herkes), 'KIZ': yalnızca kızlar, 'ERKEK': yalnızca erkekler.
ALTER TABLE monthly_programs ADD COLUMN IF NOT EXISTS gender VARCHAR(10);

ALTER TABLE monthly_programs
    ADD CONSTRAINT chk_monthly_programs_gender CHECK (gender IS NULL OR gender IN ('KIZ', 'ERKEK'));

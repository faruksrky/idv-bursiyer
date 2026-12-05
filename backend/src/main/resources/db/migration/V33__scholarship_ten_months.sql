-- Burs 10 ay verilir: Ekim–Temmuz. Aidat yine her ay (yılda 12) tahakkuk eder.
UPDATE system_settings
SET setting_value = '10,11,12,1,2,3,4,5,6,7',
    description = 'Bağışçı carisi: burs tahakkuku yapılan aylar (10 ay, Ekim–Temmuz). Aidat her ay tahakkuk eder.',
    updated_at = NOW()
WHERE setting_key = 'member_scholarship_months';

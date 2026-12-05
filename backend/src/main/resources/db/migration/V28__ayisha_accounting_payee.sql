ALTER TABLE scholars
    ADD COLUMN IF NOT EXISTS accounting_payee_name VARCHAR(255),
    ADD COLUMN IF NOT EXISTS accounting_note TEXT;

INSERT INTO scholars (
    first_name, last_name, tc_no, email, phone, university, faculty, department, class_year,
    status, active, scholarship_start, accounting_payee_name, accounting_note, created_at, updated_at
)
SELECT
    'Ayisha Abdallah',
    'Muktar',
    a.tc_no,
    a.email,
    a.phone,
    a.university,
    a.faculty,
    a.department,
    a.class_year,
    'OGRENCI',
    true,
    CURRENT_DATE,
    'Ibrahim Efe',
    'Ayisha Abdallah Muktar Türkiye Cumhuriyeti vatandaşı olmadığı için ödeme Ibrahim Efe''ye yapılacak.',
    NOW(),
    NOW()
FROM applications a
WHERE a.full_name = 'Ayisha Abdallah Muktar'
  AND a.scholar_id IS NULL
  AND NOT EXISTS (SELECT 1 FROM scholars s WHERE s.tc_no = a.tc_no);

UPDATE applications a
SET status = 'ACCEPTED',
    scholar_id = s.id,
    updated_at = NOW()
FROM scholars s
WHERE a.full_name = 'Ayisha Abdallah Muktar'
  AND s.tc_no = a.tc_no
  AND (a.scholar_id IS NULL OR a.status <> 'ACCEPTED');

UPDATE scholars
SET accounting_payee_name = 'Ibrahim Efe',
    accounting_note = 'Ayisha Abdallah Muktar Türkiye Cumhuriyeti vatandaşı olmadığı için ödeme Ibrahim Efe''ye yapılacak.',
    updated_at = NOW()
WHERE first_name = 'Ayisha Abdallah'
  AND last_name = 'Muktar';

UPDATE system_settings
SET setting_value = (
        SELECT string_agg(id::text, ',' ORDER BY id)
        FROM (
            SELECT DISTINCT trim(part)::bigint AS id
            FROM unnest(string_to_array(system_settings.setting_value, ',')) AS part
            WHERE trim(part) ~ '^[0-9]+$'
              AND trim(part)::bigint > 0
            UNION
            SELECT s.id
            FROM scholars s
            WHERE s.first_name = 'Ayisha Abdallah'
              AND s.last_name = 'Muktar'
        ) ids
    ),
    updated_at = NOW()
WHERE setting_key = 'accounting_extra_scholar_ids';

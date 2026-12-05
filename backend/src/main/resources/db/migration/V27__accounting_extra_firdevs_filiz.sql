-- Firdevs Filiz (bursiyer 101) mülakatı geçip kabul edildi. Muhasebe listesine eklenir.
UPDATE system_settings
SET setting_value = (
        SELECT string_agg(id::text, ',' ORDER BY id)
        FROM (
            SELECT DISTINCT trim(part)::bigint AS id
            FROM unnest(string_to_array(system_settings.setting_value, ',')) AS part
            WHERE trim(part) ~ '^[0-9]+$'
              AND trim(part)::bigint > 0
            UNION
            SELECT 101::bigint
        ) ids
    ),
    updated_at = NOW()
WHERE setting_key = 'accounting_extra_scholar_ids';
